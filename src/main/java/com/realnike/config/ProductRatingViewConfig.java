package com.realnike.config;

import com.realnike.product.dto.ProductResponse;
import com.realnike.review.ReviewRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.util.*;

@Configuration
public class ProductRatingViewConfig implements WebMvcConfigurer {
    private final ReviewRepository reviews;
    public ProductRatingViewConfig(ReviewRepository reviews) { this.reviews = reviews; }
    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView view) {
                if (view == null || !Set.of("home/index", "product/category", "product/detail", "promotion/detail").contains(Objects.toString(view.getViewName(), ""))) return;
                Set<Long> ids = new HashSet<>();
                for (String key : List.of("allProducts", "topPromoProducts", "soonPromoProducts", "products", "relatedProducts", "product")) {
                    Object value = view.getModel().get(key);
                    if (value instanceof ProductResponse p && p.getId() != null) ids.add(p.getId());
                    if (value instanceof Iterable<?> items) for (Object item : items)
                        if (item instanceof ProductResponse p && p.getId() != null) ids.add(p.getId());
                }
                Map<Long, Double> averages = new HashMap<>();
                Map<Long, Long> counts = new HashMap<>();
                if (!ids.isEmpty()) for (Object[] row : reviews.summarizeRatings(ids)) {
                    Long id = ((Number) row[0]).longValue();
                    averages.put(id, ((Number) row[1]).doubleValue());
                    counts.put(id, ((Number) row[2]).longValue());
                }
                view.addObject("rnRatingAverages", averages);
                view.addObject("rnRatingCounts", counts);
            }
        });
    }
}
