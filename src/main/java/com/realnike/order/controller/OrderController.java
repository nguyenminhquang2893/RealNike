package com.realnike.order.controller;

import com.realnike.cart.dto.CartItemResponse;
import com.realnike.cart.service.CartService;
import com.realnike.order.dto.CheckoutRequest;
import com.realnike.order.dto.OrderResponse;
import com.realnike.order.service.OrderMailService;
import com.realnike.order.service.OrderService;
import com.realnike.order.service.PayOSService;
import com.realnike.user.dto.AddressResponse;
import com.realnike.user.service.AddressService;
import com.realnike.voucher.VoucherService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.Map;

@Controller
@RequiredArgsConstructor
public class OrderController {

    private final CartService cartService;
    private final com.realnike.order.service.PayOSDraftService draftService;
    private final AddressService addressService;
    private final OrderService orderService;
    private final PayOSService payOSService;
    private final VoucherService voucherService;
    private final OrderMailService orderMailService;
    private final com.realnike.order.repository.PaymentRepository paymentRepository;

    @GetMapping("/payment/payos/checkout-return")
    public String draftReturn(@RequestParam Long code, Principal principal) {
        if(principal==null)return "redirect:/auth";
        try { var d=draftService.status(code,principal.getName());
            if("PAID".equals(d.state()) && d.orderId()!=null) return "redirect:/checkout/success/"+d.orderId();
        } catch(RuntimeException ignored) {}
        return "redirect:/checkout";
    }

    @GetMapping("/checkout")
    public String checkoutPage(Model model, Principal principal, HttpSession session) {
        if (principal == null) return "redirect:/auth";
        boolean isLogged = principal != null;
        String identifier = isLogged ? principal.getName() : session.getId();

        List<CartItemResponse> cartItems = cartService.getCartByUser(identifier, isLogged);
        if (cartItems.isEmpty() && draftService.active(principal.getName()) == null) {
            return "redirect:/cart";
        }

        model.addAttribute("isLogged", isLogged);
        model.addAttribute("cartItems", cartItems);

        if (isLogged) {
            List<AddressResponse> addresses = addressService.getMyAddresses(principal.getName());
            AddressResponse defaultAddress = addresses.stream()
                    .filter(a -> Boolean.TRUE.equals(a.getIsDefault()))
                    .findFirst()
                    .orElse(addresses.isEmpty() ? null : addresses.get(0));

            model.addAttribute("addresses", addresses);
            model.addAttribute("defaultAddress", defaultAddress);
            model.addAttribute("vouchers", voucherService.getAvailableVouchers());
        } else {
            model.addAttribute("addresses", List.of());
            model.addAttribute("vouchers", List.of());
        }

        BigDecimal totalPrice = cartItems.stream()
                .map(CartItemResponse::getSubTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        model.addAttribute("totalPrice", totalPrice);
        model.addAttribute("shippingFee", BigDecimal.ZERO);
        model.addAttribute("finalAmount", totalPrice);
        model.addAttribute("checkoutRequest", new CheckoutRequest());

        return "order/checkout";
    }

    @PostMapping("/checkout/place")
    public String placeOrder(@ModelAttribute CheckoutRequest request,
                             Principal principal,
                             HttpSession session,
                             RedirectAttributes redirectAttributes) {
        try {
            if (principal == null) return "redirect:/auth";
            if ("PAYOS".equalsIgnoreCase(request.getPaymentMethod())) return "redirect:/checkout";
            Long orderId = orderService.placeOrder(principal.getName(), request);

            String method = request.getPaymentMethod() == null ? "COD" : request.getPaymentMethod().trim().toUpperCase();

            if ("PAYOS".equals(method)) {
                return "redirect:/payment/payos/wait/" + orderId;
            }

            return "redirect:/checkout/success/" + orderId;

        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/checkout";
        }
    }

    @GetMapping("/checkout/success/{id}")
    public String checkoutSuccess(@PathVariable Long id, Model model, Principal principal) {
        if (principal == null) return "redirect:/auth";
        boolean isLogged = principal != null;

        OrderResponse order = isLogged
                ? orderService.getOrderDetail(id, principal.getName())
                : orderService.getGuestOrderDetail(id);

        model.addAttribute("order", order);
        model.addAttribute("isLogged", isLogged);

        return "order/success";
    }

    @GetMapping("/payment/qr/{id}")
    public String qrPayment(@PathVariable Long id, Model model, Principal principal) {
        OrderResponse order = principal != null
                ? orderService.getOrderDetail(id, principal.getName())
                : orderService.getGuestOrderDetail(id);

        model.addAttribute("order", order);
        return "order/qr_payment";
    }

    @GetMapping("/payment/payos/wait/{id}")
    public String waitPayOS(@PathVariable Long id, Principal principal, Model model) {
        if (principal == null) return "redirect:/auth";
        var order = orderService.getOrderDetail(id, principal.getName());
        var payment = paymentRepository.findByOrderId(id).orElseThrow();
        if (!"PAYOS".equals(payment.getPaymentMethod()) || payment.getStatus() != com.realnike.order.enums.PaymentStatus.UNPAID)
            return "redirect:/checkout/success/" + id;
        model.addAttribute("order", order);
        model.addAttribute("checkoutUrl", payment.getCheckoutUrl());
        model.addAttribute("payable", order.getFinalAmount() != null && order.getFinalAmount().signum() > 0
                && payment.getAmount() != null && payment.getAmount().compareTo(order.getFinalAmount()) == 0);
        return "order/payos_wait";
    }

    @PostMapping("/payment/payos/start/{id}")
    public String startPayOS(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        if (principal == null) return "redirect:/auth";
        orderService.getOrderDetail(id, principal.getName());
        try { return "redirect:" + payOSService.createPaymentLink(id); }
        catch (RuntimeException e) { flash.addFlashAttribute("paymentError", "Không thể mở link PayOS. Kiểm tra cấu hình hoặc thử lại sau."); return "redirect:/payment/payos/wait/" + id; }
    }

    @PostMapping("/api/payment/payos/prepare/{id}")
    @ResponseBody
    public ResponseEntity<?> preparePayOS(@PathVariable Long id, Principal principal) {
        if (principal == null) return ResponseEntity.status(401).build();
        try { orderService.getOrderDetail(id, principal.getName()); }
        catch (RuntimeException e) { return ResponseEntity.status(404).build(); }
        try {
            String url = payOSService.createPaymentLink(id);
            var prepared = paymentRepository.findByOrderId(id).orElseThrow();
            return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(Map.of("checkoutUrl", url, "qrCode", prepared.getQrCode() == null ? "" : prepared.getQrCode()));
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(OrderController.class).warn("Không tạo được link PayOS cho đơn {} ({})", id, e.getClass().getSimpleName());
            return ResponseEntity.badRequest().body(Map.of("message", "Không tạo được link PayOS. Kiểm tra số tiền, cấu hình API và kết nối mạng."));
        }
    }

    @GetMapping("/api/payment/payos/status/{id}")
    @ResponseBody
    public ResponseEntity<?> paymentStatus(@PathVariable Long id, Principal principal) {
        if (principal == null) return ResponseEntity.status(401).build();
        try { orderService.getOrderDetail(id, principal.getName()); }
        catch (RuntimeException e) { return ResponseEntity.status(404).build(); }
        var payment = paymentRepository.findByOrderId(id).orElse(null);
        if (payment == null || !"PAYOS".equals(payment.getPaymentMethod())) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(Map.of("status", payment.getStatus().name()));
    }

    @GetMapping("/payment/payos/return")
    public String payosReturn(@RequestParam Long orderId, Principal principal, RedirectAttributes redirectAttributes) {
        try {
            if (principal == null) return "redirect:/auth";
            orderService.getOrderDetail(orderId, principal.getName());
            payOSService.syncPaymentStatus(orderId);

            redirectAttributes.addFlashAttribute("success", "Đã kiểm tra trạng thái thanh toán.");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/payment/payos/wait/" + orderId;
    }

    @GetMapping("/payment/payos/cancel")
    public String payosCancel(@RequestParam Long orderId, Principal principal, RedirectAttributes redirectAttributes) {
        try {
            if (principal == null) return "redirect:/auth";
            orderService.getOrderDetail(orderId, principal.getName());
            payOSService.cancelPayOSOrder(orderId);
            redirectAttributes.addFlashAttribute("error", "Đã kiểm tra trạng thái giao dịch.");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/payment/payos/wait/" + orderId;
    }

    @GetMapping("/api/vouchers/check")
    @ResponseBody
    public ResponseEntity<?> checkVoucher(@RequestParam String code,
                                          @RequestParam BigDecimal total) {
        try {
            BigDecimal discount = voucherService.calculateDiscount(code, total);

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "discountAmount", discount,
                    "message", "Áp dụng mã giảm giá thành công!"
            ));
        } catch (RuntimeException e) {
            return ResponseEntity.ok(Map.of(
                    "success", false,
                    "discountAmount", BigDecimal.ZERO,
                    "message", e.getMessage()
            ));
        }
    }

    @PostMapping("/payment/qr/confirm/{id}")
    public String confirmManualTransfer(@PathVariable Long id,
                                        Principal principal,
                                        RedirectAttributes redirectAttributes) {
        try {
            if (principal == null) {
                throw new RuntimeException("Vui lòng đăng nhập để xác nhận thanh toán");
            }

            orderService.markManualTransferWaitingConfirm(id, principal.getName());
            redirectAttributes.addFlashAttribute("success", "Đã gửi yêu cầu xác nhận thanh toán. Vui lòng chờ admin kiểm tra.");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }

        return principal != null ? "redirect:/profile/orders/" + id : "redirect:/checkout/success/" + id;
    }
}
