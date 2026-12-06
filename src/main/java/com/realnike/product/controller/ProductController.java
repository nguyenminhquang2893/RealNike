package com.realnike.product.controller;

import com.realnike.product.dto.CategoryResponse;
import com.realnike.product.dto.ProductResponse;
import com.realnike.product.dto.ProductVariantResponse;
import com.realnike.product.service.CategoryService;
import com.realnike.product.service.ProductService;
import com.realnike.review.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
public class ProductController {
    private final ProductService productService;
    private final CategoryService categoryService;

    private final ReviewService reviewService;

    @GetMapping("/product/{id}")
    public String getProductDetail(@PathVariable Long id, Model model) {
        ProductResponse product = productService.getProductDetail(id);

        model.addAttribute("product", product);
        model.addAttribute("variants", product.getVariants());

        Map<String, ProductVariantResponse> galleryVariants =
                product.getVariants()
                        .stream()
                        .collect(Collectors.toMap(
                                ProductVariantResponse::getColorName,
                                v -> v,
                                (existing, replacement) -> existing
                        ));

        model.addAttribute(
                "galleryVariants",
                new ArrayList<>(galleryVariants.values())
        );

        model.addAttribute("canReview", false);
        model.addAttribute("reviews", reviewService.getProductReviews(id));

        List<ProductResponse> relatedProducts = productService.getAllActiveProducts()
                .stream()
                .filter(p -> !p.getId().equals(product.getId()))
                .filter(p -> p.getCategoryId() != null
                        && product.getCategoryId() != null
                        && p.getCategoryId().equals(product.getCategoryId()))
                .limit(8)
                .toList();

        model.addAttribute("relatedProducts", relatedProducts);

        return "product/detail";
    }

    @GetMapping("/category/{id}")
    public String getProductsByCategory(
            @PathVariable Long id,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) List<String> brands,
            @RequestParam(required = false) List<String> materials,
            @RequestParam(required = false) List<String> sizes,
            @RequestParam(required = false) List<String> colors,
            @RequestParam(defaultValue = "false") boolean inStock,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "8") int size,
            @RequestParam(required = false) String sort,
            Model model) {

        page = Math.max(0, Math.min(page, 100000)); size = Math.max(1, Math.min(size, 48));
        CategoryResponse currentCategory = categoryService.getById(id);

        Page<ProductResponse> productPage =
                productService.getProductsByCategoryIdPage(
                        id,
                        minPrice,
                        maxPrice,
                        brands,
                        materials,
                        sizes, colors, inStock,
                        sort,
                        page,
                        size
                );

        model.addAttribute("category", currentCategory);
        model.addAttribute("products", productPage.getContent());
        model.addAttribute("productPage", productPage);

        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", productPage.getTotalPages());
        model.addAttribute("totalItems", productPage.getTotalElements());
        model.addAttribute("size", size);
        model.addAttribute("selectedSort", sort);

        model.addAttribute("brands", productService.getBrandsByCategory(id));
        model.addAttribute("materials", productService.getMaterialsByCategory(id));

        model.addAttribute("minPrice", minPrice);
        model.addAttribute("maxPrice", maxPrice);

        model.addAttribute("selectedBrands", brands);
        model.addAttribute("selectedMaterials", materials);
        model.addAttribute("selectedSizes", sizes);
        model.addAttribute("selectedColors", colors);
        model.addAttribute("inStock", inStock);
        model.addAttribute("filterSizes", productService.getAllSizes().stream().map(v -> v.getSizeName()).filter(java.util.Objects::nonNull).distinct().sorted().toList());
        model.addAttribute("filterColors", productService.getAllColors().stream().map(v -> v.getColorName()).filter(java.util.Objects::nonNull).distinct().sorted().toList());

        return "product/category";
    }

    //search
    // search
    @GetMapping("/search")
    public String searchProducts(
            @RequestParam(required = false, name = "kw") String keyword,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) List<String> brands,
            @RequestParam(required = false) List<String> materials,
            @RequestParam(required = false) List<String> sizes,
            @RequestParam(required = false) List<String> colors,
            @RequestParam(defaultValue = "false") boolean inStock,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "8") int size,
            @RequestParam(required = false) String sort,
            Model model) {

        page = Math.max(0, Math.min(page, 100000)); size = Math.max(1, Math.min(size, 48));
        Page<ProductResponse> productPage = productService.searchProductsPage(
                keyword,
                minPrice,
                maxPrice,
                brands,
                materials,
                sizes, colors, inStock,
                sort,
                page,
                size
        );

        CategoryResponse searchCategory = CategoryResponse.builder()
                .id(null)
                .name("Kết quả tìm kiếm")
                .parentId(null)
                .parentName(null)
                .build();

        model.addAttribute("category", searchCategory);
        model.addAttribute("products", productPage.getContent());
        model.addAttribute("productPage", productPage);

        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", productPage.getTotalPages());
        model.addAttribute("totalItems", productPage.getTotalElements());
        model.addAttribute("size", size);

        model.addAttribute("searchKeyword", keyword);
        model.addAttribute("isSearchPage", true);

        model.addAttribute("selectedSort", sort);
        model.addAttribute("minPrice", minPrice);
        model.addAttribute("maxPrice", maxPrice);
        model.addAttribute("selectedBrands", brands);
        model.addAttribute("selectedMaterials", materials);
        model.addAttribute("selectedSizes", sizes);
        model.addAttribute("selectedColors", colors);
        model.addAttribute("inStock", inStock);
        model.addAttribute("filterSizes", productService.getAllSizes().stream().map(v -> v.getSizeName()).filter(java.util.Objects::nonNull).distinct().sorted().toList());
        model.addAttribute("filterColors", productService.getAllColors().stream().map(v -> v.getColorName()).filter(java.util.Objects::nonNull).distinct().sorted().toList());

        model.addAttribute("brands", productService.getBrandsForSearch(keyword));
        model.addAttribute("materials", productService.getMaterialsForSearch(keyword));

        return "product/category";
    }



}