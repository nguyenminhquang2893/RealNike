package com.realnike.cart.controller;

import com.realnike.cart.dto.CartItemRequest;
import com.realnike.cart.service.CartService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartApiController {

    private final CartService cartService;
    private final com.realnike.dashboard.service.BehaviorService behaviorService;


    public record GuestBatch(String batchId, java.util.List<CartItemRequest> items) {}

    private boolean valid(java.util.List<CartItemRequest> items) {
        return items != null && items.size() <= 100 && items.stream().allMatch(i -> i != null && i.getProductVariantId() != null && i.getProductVariantId() > 0 && i.getQuantity() != null && i.getQuantity() > 0 && i.getQuantity() <= 999)
            && items.stream().map(CartItemRequest::getProductVariantId).distinct().count() == items.size();
    }

    @PostMapping("/guest/quote")
    public ResponseEntity<?> quote(@RequestBody java.util.List<CartItemRequest> items) {
        if (!valid(items)) return ResponseEntity.badRequest().body("Giỏ hàng không hợp lệ");
        java.util.List<com.realnike.cart.dto.CartItemResponse> result = new java.util.ArrayList<>();
        for (CartItemRequest i : items) {
            try { result.add(cartService.quoteGuest(i.getProductVariantId(), i.getQuantity())); }
            catch (IllegalArgumentException ignored) { }
        }
        return ResponseEntity.ok(result);
    }

    @PostMapping("/guest/track")
    public ResponseEntity<?> track(@RequestBody CartItemRequest item) {
        if (!valid(java.util.Collections.singletonList(item))) return ResponseEntity.badRequest().build();
        try { behaviorService.cart(item.getProductVariantId(), item.getQuantity()); } catch (Exception ignored) { }
        return ResponseEntity.ok().build();
    }

    @PostMapping("/guest/import")
    public ResponseEntity<?> importCart(@RequestBody GuestBatch batch, Principal principal, HttpSession session) {
        if (principal == null) return ResponseEntity.status(401).build();
        if (batch == null || batch.batchId() == null || !batch.batchId().matches("[a-zA-Z0-9-]{1,80}") || !valid(batch.items())) return ResponseEntity.badRequest().body("Giỏ hàng không hợp lệ");
        String key = "RN_CART_IMPORT_" + principal.getName() + "_" + batch.batchId();
        synchronized (session) {
            Object previous = session.getAttribute(key);
            if (previous != null) return ResponseEntity.ok(previous);
            try {
                var result = java.util.Map.of("adjusted", cartService.importGuest(principal.getName(), batch.items()));
                session.setAttribute(key, result);
                return ResponseEntity.ok(result);
            } catch (RuntimeException ex) { return ResponseEntity.badRequest().body("Không thể đồng bộ giỏ hàng. Vui lòng thử lại."); }
        }
    }

    // Xóa sản phẩm khỏi giỏ hàng
    @DeleteMapping("/remove/{id}")
    public ResponseEntity<?> removeCartItem(@PathVariable Long id,
                                            Principal principal,
                                            HttpSession session) {
        try {
            String identifier = (principal != null) ? principal.getName() : session.getId();
            boolean isLogged = (principal != null);

            cartService.removeCartItem(id, identifier, isLogged);
            return ResponseEntity.ok("Đã xóa sản phẩm khỏi giỏ hàng");
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }


    @GetMapping("/count")
    public ResponseEntity<Integer> getCartCount(Principal principal, HttpSession session) {

        String identifier = (principal != null) ? principal.getName() : session.getId();
        boolean isLogged = (principal != null);
        return ResponseEntity.ok(isLogged ? cartService.getCartItemCount(identifier, true) : 0);
    }

    @PostMapping("/add")
    public ResponseEntity<?> addToCart(@RequestBody CartItemRequest request,
                                       Principal principal,
                                       HttpSession session) {
        try {
            if (principal == null) return ResponseEntity.status(401).build();

            String identifier = (principal != null) ? principal.getName() : session.getId();
            boolean isLogged = (principal != null);

            cartService.addToCart(identifier, isLogged, request);
            try { behaviorService.cart(request.getProductVariantId(), request.getQuantity()); } catch (Exception ignored) { /* tracking must not block shopping */ }
            return ResponseEntity.ok("Đã thêm vào giỏ hàng thành công!");
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PutMapping("/update/{id}")
    public ResponseEntity<?> updateQuantity(@PathVariable Long id,
                                            @RequestParam Integer quantity,
                                            Principal principal,
                                            HttpSession session) {
        try {
            String identifier = (principal != null) ? principal.getName() : session.getId();
            boolean isLogged = (principal != null);

            cartService.updateQuantity(id, quantity, identifier, isLogged);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }


}