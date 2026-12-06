package com.realnike.promotion;

import com.realnike.product.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/admin/promotions")
@RequiredArgsConstructor
public class AdminPromotionController {

    private final PromotionService promotionService;
    private final CategoryService categoryService;
    private final com.realnike.product.repository.ProductRepository productRepository;

    // View Giao diện
    @GetMapping
    public String index(Model model) {
        model.addAttribute("categories", categoryService.findAll());
        model.addAttribute("products", productRepository.findByStatus("ACTIVE"));
        return "admin/promotion/promotion_management";
    }

    // API Lấy danh sách
    @GetMapping("/api")
    @ResponseBody
    public ResponseEntity<?> getAllPromotions() {
        return ResponseEntity.ok(promotionService.findAll());
    }

    // API Thêm/Sửa
    @PostMapping("/api")
    @ResponseBody
    public ResponseEntity<?> savePromotion(@RequestBody Promotion promotion) {
        try { return ResponseEntity.ok(promotionService.save(promotion)); }
        catch (IllegalArgumentException ex) { return ResponseEntity.badRequest().body(ex.getMessage()); }
    }

    // API Xóa
    @DeleteMapping("/api/{id}")
    @ResponseBody
    public ResponseEntity<?> deletePromotion(@PathVariable Long id) {
        promotionService.deleteById(id);
        return ResponseEntity.ok().build();
    }
}