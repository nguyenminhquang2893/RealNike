package com.realnike.product.service;

import com.realnike.product.dto.CategoryResponse;
import com.realnike.product.entity.Category;
import com.realnike.product.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class CategoryService {

    private final CategoryRepository categoryRepository;

    // Lấy danh mục gốc (để làm Menu cha)
    @Transactional(readOnly = true)
    public List<CategoryResponse> getRootCategories() {
        return categoryRepository.findByParentIsNull().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    // Lấy danh mục con (khi hover vào menu cha)
    @Transactional(readOnly = true)
    public List<CategoryResponse> getSubCategories(Long parentId) {
        return categoryRepository.findByParentId(parentId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }


    private CategoryResponse toResponse(Category category) {
        // Map danh sách danh mục con (nếu có)
        List<CategoryResponse> subs = category.getSubCategories() != null ?
                category.getSubCategories().stream()
                        .map(sub -> CategoryResponse.builder()
                                .id(sub.getId())
                                .name(sub.getName())
                                .parentId(category.getId())
                                .build())
                        .collect(Collectors.toList()) : null;

        return CategoryResponse.builder()
                .id(category.getId())
                .name(category.getName())
                .parentId(category.getParent() != null ? category.getParent().getId() : null)
                .parentName(category.getParent() != null ? category.getParent().getName() : null)
                .subCategories(subs) // TRUYỀN VÀO ĐÂY
                .build();
    }


    @Transactional(readOnly = true)
    public CategoryResponse getById(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy danh mục"));
        return toResponse(category);
    }






    @Transactional(readOnly = true)
    public List<CategoryResponse> getSubCategoriesForForm() {
        // Lấy tất cả danh mục
        return categoryRepository.findAll().stream()
                // Chỉ lọc lấy các danh mục CON (có parent khác null)
                .filter(c -> c.getParent() != null)
                .map(c -> {
                    CategoryResponse res = toResponse(c);
                    // Format lại tên hiển thị cho Admin dễ nhìn: "Tên Cha -> Tên Con"
                    res.setName(c.getParent().getName() + " -> " + c.getName());
                    return res;
                })
                .collect(Collectors.toList());
    }


    public List<CategoryResponse> findAll() {
        return categoryRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }
}