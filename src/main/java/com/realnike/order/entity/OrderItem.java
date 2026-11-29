package com.realnike.order.entity;

import com.realnike.product.entity.ProductVariant;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "order_item")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "OrderItemID")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "OrderID", nullable = false)
    private Order order;


    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ProductVariantID")
    private ProductVariant productVariant;


    @Column(name = "product_name")
    private String productName;

    @Column(precision = 10, scale = 2)
    private BigDecimal price;

    private Integer quantity;
    private String color;
    private String size;
}