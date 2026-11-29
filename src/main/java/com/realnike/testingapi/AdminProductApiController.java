package com.realnike.testingapi;

import com.realnike.product.dto.ProductRequest;
import com.realnike.product.service.ProductService;
import com.realnike.product.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/products")
public class AdminProductApiController {

    private final ProductService productService;
    private final ProductRepository productRepository;

    // API sửa sản phẩm
    @PutMapping("/{id}")
    public ResponseEntity<?> updateProduct(@PathVariable Long id,
                                           @RequestBody ProductRequest request) {
        try {
            request.setId(id);

            if (request.getName() == null || request.getName().trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of(
                        "message", "Tên sản phẩm không được để trống"
                ));
            }

            String cleanName = request.getName().trim();

            var existing = productRepository.findByName(cleanName);
            if (existing.isPresent() && !existing.get().getId().equals(id)) {
                return ResponseEntity.badRequest().body(Map.of(
                        "message", "Tên sản phẩm '" + cleanName + "' đã tồn tại"
                ));
            }

            request.setName(cleanName);

            productService.saveProduct(request);

            return ResponseEntity.ok(Map.of(
                    "message", "Sửa sản phẩm thành công"
            ));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", e.getMessage()
            ));
        }
    }
}