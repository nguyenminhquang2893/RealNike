package com.realnike.tryon.repository;

import com.realnike.tryon.entity.VirtualTryOn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VirtualTryOnRepository extends JpaRepository<VirtualTryOn, Long> {

    List<VirtualTryOn> findTop20ByProductIdAndSessionIdOrderByCreatedAtDesc(
            Long productId,
            String sessionId
    );
}