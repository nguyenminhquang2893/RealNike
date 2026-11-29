package com.realnike.order.mapper;

import com.realnike.order.dto.OrderItemResponse;
import com.realnike.order.dto.OrderResponse;
import com.realnike.order.entity.Order;
import com.realnike.order.entity.OrderItem;
import com.realnike.order.entity.Payment;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class OrderMapper {

    public static OrderResponse toResponse(Order order) {

        return toResponse(order, null);
    }

    public static OrderResponse toResponse(Order order, Payment payment) {
        if (order == null) return null;

        BigDecimal total = order.getTotalPrice() != null ? order.getTotalPrice() : BigDecimal.ZERO;
        BigDecimal ship = order.getShippingFee() != null ? order.getShippingFee() : BigDecimal.ZERO;
        BigDecimal discount = order.getDiscountAmount() != null ? order.getDiscountAmount() : BigDecimal.ZERO;

        BigDecimal finalAmount = total.add(ship).subtract(discount);

        return OrderResponse.builder()
                .id(order.getId())
                .receiverName(order.getReceiverName())
                .receiverPhone(order.getReceiverPhone())
                .shippingAddress(order.getShippingAddress())
                .totalPrice(total)
                .shippingFee(ship)
                .discountAmount(discount)
                .finalAmount(finalAmount)
                .orderStatus(order.getOrderStatus())
                .paymentStatus(payment != null ? payment.getStatus() : null)
                .paymentMethod(payment != null ? payment.getPaymentMethod() : null)
                .items(toItemResponseList(order.getOrderItems()))
                .voucherCode(
                        order.getVoucher() != null
                                ? order.getVoucher().getCode()
                                : null
                )
                .build();
    }

    private static List<OrderItemResponse> toItemResponseList(List<OrderItem> items) {
        if (items == null) return Collections.emptyList();
        return items.stream()
                .map(OrderMapper::toItemResponse)
                .collect(Collectors.toList());
    }

    private static OrderItemResponse toItemResponse(OrderItem item) {
        if (item == null) return null;

        BigDecimal price = item.getPrice() != null ? item.getPrice() : BigDecimal.ZERO;
        BigDecimal qty = new BigDecimal(item.getQuantity() != null ? item.getQuantity() : 0);

        return OrderItemResponse.builder()
                .id(item.getId())

                .productId(
                        item.getProductVariant() != null
                                ? item.getProductVariant().getProduct().getId()
                                : null
                )

                .variantId(
                        item.getProductVariant() != null
                                ? item.getProductVariant().getId()
                                : null
                )

                .productName(item.getProductName())
                .color(item.getColor())
                .size(item.getSize())
                .price(price)
                .quantity(item.getQuantity())
                .subTotal(price.multiply(qty))
                .build();
    }
}