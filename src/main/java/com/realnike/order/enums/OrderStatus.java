package com.realnike.order.enums;

public enum OrderStatus {
    PENDING,        // Chờ xác nhận
    PROCESSING,     // Đang chuẩn bị hàng
    SHIPPING,       // Đang giao hàng
    DELIVERED,
    CANCELLED
}