package com.realnike.testingapi;

import com.realnike.order.dto.CheckoutRequest;
import com.realnike.order.dto.OrderResponse;
import com.realnike.order.service.OrderService;
import com.realnike.order.service.PayOSService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/orders")
public class OrderApiController {

    private final OrderService orderService;
    private final PayOSService payOSService;

    // UC: Đặt hàng
    @PostMapping("/place")
    public ResponseEntity<?> placeOrder(@RequestBody CheckoutRequest request,
                                        Principal principal,
                                        HttpSession session) {
        try {
            Long orderId;

            if (principal != null) {
                orderId = orderService.placeOrder(principal.getName(), request);
            } else {
                orderId = orderService.placeGuestOrder(session.getId(), request);
            }

            String method = request.getPaymentMethod() == null
                    ? "COD"
                    : request.getPaymentMethod().trim().toUpperCase();

            Map<String, Object> response = new HashMap<>();
            response.put("message", "Đặt hàng thành công");
            response.put("orderId", orderId);
            response.put("paymentMethod", method);

            if ("PAYOS".equals(method)) {
                String checkoutUrl = payOSService.createPaymentLink(orderId);
                response.put("checkoutUrl", checkoutUrl);
                response.put("message", "Tạo đơn hàng thành công, vui lòng thanh toán PayOS");
            }

            return ResponseEntity.ok(response);

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", e.getMessage()
            ));
        }
    }

    // Xem chi tiết đơn sau khi đặt
    @GetMapping("/{id}")
    public ResponseEntity<?> getOrderDetail(@PathVariable Long id,
                                            Principal principal) {
        try {
            OrderResponse order = principal != null
                    ? orderService.getOrderDetail(id, principal.getName())
                    : orderService.getGuestOrderDetail(id);

            return ResponseEntity.ok(Map.of(
                    "message", "Lấy chi tiết đơn hàng thành công",
                    "order", order
            ));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", e.getMessage()
            ));
        }
    }
}