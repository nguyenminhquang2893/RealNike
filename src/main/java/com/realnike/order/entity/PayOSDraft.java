package com.realnike.order.entity;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
@Entity @Table(name="rn_payos_draft") @Getter @Setter @NoArgsConstructor
public class PayOSDraft {
 @Id @Column(name="draft_code") private Long code;
 @Column(name="user_id",nullable=false) private Long userId;
 @Column(nullable=false) private String state;
 @Column(nullable=false,precision=12,scale=2) private BigDecimal amount;
 @Column(name="snapshot_json",columnDefinition="TEXT",nullable=false) private String snapshot;
 @Column(name="checkout_url",columnDefinition="TEXT") private String checkoutUrl;
 @Column(name="qr_code",columnDefinition="TEXT") private String qrCode;
 @Column(name="order_id") private Long orderId;
 @Column(name="created_at",nullable=false) private LocalDateTime createdAt;
}
