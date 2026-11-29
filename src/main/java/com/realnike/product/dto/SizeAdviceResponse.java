package com.realnike.product.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SizeAdviceResponse {

    private boolean success;
    private String recommendedSize;
    private Long variantId;
    private String reason;
    private String message;
}