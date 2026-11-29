package com.realnike.order.archive.repository;

import com.realnike.order.archive.entity.OrderArchiveLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderArchiveLogRepository extends JpaRepository<OrderArchiveLog, Long> {

    List<OrderArchiveLog> findAllByOrderByCreatedAtDesc();
}