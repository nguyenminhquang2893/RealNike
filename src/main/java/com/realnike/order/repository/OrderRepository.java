package com.realnike.order.repository;

import com.realnike.order.entity.Order;
import com.realnike.order.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {


    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> lockById(@Param("id") Long id);

    List<Order> findByOrderStatus(OrderStatus orderStatus);

    @Query("SELECT o FROM Order o LEFT JOIN FETCH o.orderItems WHERE o.id = :orderId")
    Optional<Order> findByIdWithItems(@Param("orderId") Long orderId);

    boolean existsByUserIdAndVoucherId(Long userId, Long voucherId);

    Page<Order> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    // Đếm tổng số đơn hàng
    long count();

    @Query("""
    SELECT DISTINCT o FROM Order o
    LEFT JOIN FETCH o.orderItems i
    LEFT JOIN FETCH i.productVariant v
    LEFT JOIN FETCH v.product p
    LEFT JOIN FETCH v.color
    LEFT JOIN FETCH v.size
    WHERE LOWER(o.guestEmail) = LOWER(:email)
    ORDER BY o.id DESC
    """)
    List<Order> findGuestOrdersWithItemsByEmail(@Param("email") String email);

    @Query("""
    SELECT DISTINCT o FROM Order o
    LEFT JOIN FETCH o.orderItems i
    LEFT JOIN FETCH i.productVariant v
    LEFT JOIN FETCH v.product p
    LEFT JOIN FETCH v.color
    LEFT JOIN FETCH v.size
    WHERE o.user.id = :userId
    ORDER BY o.id DESC
    """)
    List<Order> findByUserIdWithItems(@Param("userId") Long userId);

    @Query("""
    SELECT COALESCE(SUM(o.totalPrice + o.shippingFee - o.discountAmount), 0)
    FROM Order o
            WHERE o.orderStatus = com.realnike.order.enums.OrderStatus.DELIVERED
            AND (o.restoredFromArchive = false OR o.restoredFromArchive IS NULL)
    """)
    BigDecimal calculateTotalRevenueAllTime();

    @Query("""
        SELECT DISTINCT o FROM Order o
        LEFT JOIN FETCH o.orderItems i
        LEFT JOIN FETCH i.productVariant v
        LEFT JOIN FETCH v.product p
        LEFT JOIN FETCH o.user u
        LEFT JOIN FETCH o.voucher vc
        WHERE o.orderStatus = com.realnike.order.enums.OrderStatus.DELIVERED
        AND o.createdAt <= :archivedUntil
        ORDER BY o.id ASC
        """)
    List<Order> findDeliveredOrdersForArchive(@Param("archivedUntil") LocalDateTime archivedUntil);


    @Modifying
    @Query("DELETE FROM Order o WHERE o.id IN :orderIds")
    void deleteByIdInBatchCustom(@Param("orderIds") List<Long> orderIds);


    boolean existsByOrderCode(Long orderCode);


    @Query("""
    SELECT MONTH(o.createdAt),
           COALESCE(SUM(o.totalPrice + o.shippingFee - o.discountAmount), 0)
    FROM Order o
    WHERE o.orderStatus = com.realnike.order.enums.OrderStatus.DELIVERED
    AND (o.restoredFromArchive = false OR o.restoredFromArchive IS NULL)
    AND o.createdAt BETWEEN :start AND :end
    GROUP BY MONTH(o.createdAt)
    ORDER BY MONTH(o.createdAt)
    """)
    List<Object[]> getRevenueChart(@Param("start") LocalDateTime start,
                                   @Param("end") LocalDateTime end);


    @Query("""
    SELECT 
        oi.productVariant.product.id,
        oi.productVariant.product.name,
        COALESCE(SUM(oi.quantity), 0),
        COALESCE((
            SELECT SUM(v.stockQuantity)
            FROM ProductVariant v
            WHERE v.product.id = oi.productVariant.product.id
        ), 0)
    FROM OrderItem oi
    WHERE oi.order.orderStatus <> com.realnike.order.enums.OrderStatus.CANCELLED
      AND (oi.order.restoredFromArchive = false OR oi.order.restoredFromArchive IS NULL)
      AND oi.order.createdAt BETWEEN :start AND :end
    GROUP BY oi.productVariant.product.id, oi.productVariant.product.name
    HAVING COALESCE(SUM(oi.quantity), 0) >= 1
    """)
    List<Object[]> getSoldProductSalesStats(@Param("start") LocalDateTime start,
                                            @Param("end") LocalDateTime end);


}