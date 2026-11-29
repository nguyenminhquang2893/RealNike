package com.realnike.product.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SizeAdviceRequest {

    private Long productId;
    private String productName;
    private String brand;
    private String material;
    private String productGender;
    private String selectedColor;

    private Integer customerHeight;
    private Integer customerWeight;
    private String customerGender;
    private String fitPreference;

    private List<AvailableSize> availableSizes;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AvailableSize {
        private Long variantId;
        private String sizeName;
        private String colorName;
        private Integer stock;
    }
}