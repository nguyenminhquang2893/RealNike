package com.realnike.testingapi;

import com.realnike.product.dto.ProductResponse;
import com.realnike.product.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/products")
public class ProductApiController {

    private final ProductService productService;

    // UC: Xem chi tiết sản phẩm
    @GetMapping("/{id}")
    public ResponseEntity<?> getProductDetail(@PathVariable Long id) {
        try {
            ProductResponse product = productService.getProductDetail(id);

            return ResponseEntity.ok(Map.of(
                    "message", "Lấy chi tiết sản phẩm thành công",
                    "product", product
            ));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", e.getMessage()
            ));
        }
    }
}