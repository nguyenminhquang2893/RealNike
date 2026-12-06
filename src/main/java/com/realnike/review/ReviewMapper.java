package com.realnike.review;

import java.util.stream.Collectors;

public class ReviewMapper {
    public static ReviewResponse toResponse(Review review) {
        if (review == null) return null;

        String variantInfo = review.getProductVariant() != null ?
                review.getProductVariant().getColor().getColorName() + " / " + review.getProductVariant().getSize().getSizeName() : null;

        return ReviewResponse.builder()
                .id(review.getId())
                .productId(review.getProduct() != null ? review.getProduct().getId() : null)
                .productName(review.getProduct() != null ? review.getProduct().getName() : "Không xác định")
                .userName(review.getUser().getFullName())
                .avatarUrl(com.realnike.user.service.AvatarService.display(review.getUser().getAvatarUrl()))
                .rating(review.getRating())
                .comment(review.getComment())
                .variantInfo(variantInfo)
                .createdAt(review.getCreatedAt())
                .replies(review.getReplies() != null
                        ? review.getReplies().stream().map(ReviewMapper::toResponse).collect(Collectors.toList())
                        : null)
                .build();
    }
}