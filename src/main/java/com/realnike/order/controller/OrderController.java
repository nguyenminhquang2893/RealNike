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
    private final AddressService addressService;
    private final OrderService orderService;
    private final PayOSService payOSService;
    private final VoucherService voucherService;
    private final OrderMailService orderMailService;

    @GetMapping("/checkout")
    public String checkoutPage(Model model, Principal principal, HttpSession session) {
        boolean isLogged = principal != null;
        String identifier = isLogged ? principal.getName() : session.getId();

        List<CartItemResponse> cartItems = cartService.getCartByUser(identifier, isLogged);
        if (cartItems.isEmpty()) {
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
            Long orderId = principal != null
                    ? orderService.placeOrder(principal.getName(), request)
                    : orderService.placeGuestOrder(session.getId(), request);

            String method = request.getPaymentMethod() == null ? "COD" : request.getPaymentMethod().trim().toUpperCase();

            if ("PAYOS".equals(method)) {
                String checkoutUrl = payOSService.createPaymentLink(orderId);
                return "redirect:" + checkoutUrl;
            }

            return "redirect:/checkout/success/" + orderId;

        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/checkout";
        }
    }

    @GetMapping("/checkout/success/{id}")
    public String checkoutSuccess(@PathVariable Long id, Model model, Principal principal) {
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

    @GetMapping("/payment/payos/return")
    public String payosReturn(@RequestParam Long orderId, RedirectAttributes redirectAttributes) {
        try {
            payOSService.syncPaymentStatus(orderId);

            orderMailService.sendGuestOrderDetail(orderId);

            redirectAttributes.addFlashAttribute("success", "Thanh toán PayOS thành công!");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/checkout/success/" + orderId;
    }

    @GetMapping("/payment/payos/cancel")
    public String payosCancel(@RequestParam Long orderId, RedirectAttributes redirectAttributes) {
        try {
            payOSService.cancelPayOSOrder(orderId);
            redirectAttributes.addFlashAttribute("error", "Bạn đã hủy thanh toán PayOS. Đơn hàng đã bị hủy và hoàn kho.");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/checkout/success/" + orderId;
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
