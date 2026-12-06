package com.realnike.order.repository;
import com.realnike.order.entity.PayOSDraft;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import java.util.*;
public interface PayOSDraftRepository extends JpaRepository<PayOSDraft,Long> {
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select d from PayOSDraft d where d.code=:code")
 Optional<PayOSDraft> lock(@Param("code") Long code);
 Optional<PayOSDraft> findFirstByUserIdAndStateInOrderByCreatedAtDesc(Long userId, Collection<String> states);
 org.springframework.data.domain.Page<PayOSDraft> findByStateInOrderByCreatedAtDesc(Collection<String> states, Pageable page);
 @Query("select d.code from PayOSDraft d where d.state in ('PENDING','CREATING') and d.code > :after order by d.code")
 List<Long> pending(@Param("after") long after, Pageable page);
}
