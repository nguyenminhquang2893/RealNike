package com.realnike.order.repository;

import com.realnike.order.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Query("SELECT p.order.id FROM Payment p WHERE p.paymentMethod = 'PAYOS' AND p.status = :status AND p.transactionCode IS NOT NULL AND p.order.id > :after ORDER BY p.order.id")
    List<Long> pendingPayOSIds(@Param("status") com.realnike.order.enums.PaymentStatus status,
                               @Param("after") Long after, org.springframework.data.domain.Pageable pageable);

    Optional<Payment> findByOrderId(Long orderId);

    Optional<Payment> findByTransactionCode(String transactionCode);

    @Modifying
    @Query("DELETE FROM Payment p WHERE p.order.id IN :orderIds")
    void deleteByOrderIds(@Param("orderIds") List<Long> orderIds);
}