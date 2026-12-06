package com.realnike.order.service;

import com.realnike.order.entity.Order;
import com.realnike.order.entity.Payment;
import com.realnike.order.enums.PaymentStatus;
import com.realnike.order.enums.OrderStatus;
import com.realnike.order.repository.OrderRepository;
import com.realnike.order.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.payos.PayOS;
import vn.payos.model.v2.paymentRequests.CreatePaymentLinkRequest;

import java.math.BigDecimal;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PayOSService {

    private final PayOS payOS;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final OrderService orderService;
    private final PayOSDraftService draftService;
    private final com.realnike.order.repository.PayOSDraftRepository drafts;

    @Value("${app.base-url}")
    private String baseUrl;

    @Transactional
    public String createPaymentLink(Long orderId) {
        Order order = orderRepository.lockById(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        Payment existing = paymentRepository.findByOrderId(orderId).orElseThrow();
        if (!"PAYOS".equals(existing.getPaymentMethod()) || existing.getStatus() != PaymentStatus.UNPAID
                || order.getOrderStatus() == OrderStatus.CANCELLED) throw new IllegalStateException("Không thể thanh toán đơn này");
        BigDecimal finalAmount = order.getTotalPrice()
                .add(order.getShippingFee())
                .subtract(order.getDiscountAmount());

        if (finalAmount.signum() <= 0 || existing.getAmount() == null || existing.getAmount().compareTo(finalAmount) != 0)
            throw new IllegalStateException("Số tiền đơn hàng không hợp lệ");
        finalAmount.longValueExact();
        if (existing.getCheckoutUrl() != null && !existing.getCheckoutUrl().isBlank()) return existing.getCheckoutUrl();
        Long orderCode = order.getOrderCode();
        if (orderCode == null) {
            orderCode = System.currentTimeMillis();
            order.setOrderCode(orderCode);
            orderRepository.save(order);
        }

        try {
            CreatePaymentLinkRequest request = CreatePaymentLinkRequest.builder()
                    .orderCode(orderCode)
                    .amount(finalAmount.longValueExact())
                    .description("REALNIKE DH" + order.getId())
                    .returnUrl(baseUrl + "/payment/payos/return?orderId=" + order.getId())
                    .cancelUrl(baseUrl + "/payment/payos/cancel?orderId=" + order.getId())
                    .build();

            var paymentLink = payOS.paymentRequests().create(request);

            Payment payment = paymentRepository.findByOrderId(orderId)
                    .orElseGet(() -> Payment.builder()
                            .order(order)
                            .paymentMethod("PAYOS")
                            .amount(finalAmount)
                            .status(PaymentStatus.UNPAID)
                            .build());

            payment.setPaymentMethod("PAYOS");
            payment.setTransactionCode(String.valueOf(orderCode));
            payment.setAmount(finalAmount);
            payment.setStatus(PaymentStatus.UNPAID);
            payment.setCheckoutUrl(paymentLink.getCheckoutUrl());
            payment.setQrCode(paymentLink.getQrCode());

            paymentRepository.save(payment);
            orderRepository.save(order);

            return paymentLink.getCheckoutUrl();

        } catch (Exception e) {

            throw new RuntimeException("Lỗi tạo link thanh toán PayOS: " + e.getMessage());
        }
    }

    @Transactional
    public void handleWebhook(String body) throws Exception {
        var data = payOS.webhooks().verify(body);
        var payment = paymentRepository.findByTransactionCode(String.valueOf(data.getOrderCode())).orElse(null);
        // payOS sends a sample notification when registering a webhook.
        if (payment == null) { if(drafts.existsById(Long.valueOf(String.valueOf(data.getOrderCode())))) draftService.sync(Long.valueOf(String.valueOf(data.getOrderCode()))); return; }
        if (!"PAYOS".equals(payment.getPaymentMethod())) throw new IllegalStateException("Invalid payment method");
        syncPaymentStatus(payment.getOrder().getId());
    }

    @Transactional
    public void syncPaymentStatus(Long orderId) {
        Order order = orderRepository.lockById(orderId).orElseThrow();
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy payment"));

        if (!"PAYOS".equals(payment.getPaymentMethod())) throw new IllegalStateException("Không phải thanh toán PayOS");
        if (payment.getStatus() != PaymentStatus.UNPAID) return;
        try {
            Long orderCode = Long.valueOf(payment.getTransactionCode());
            var info = payOS.paymentRequests().get(orderCode);

            String status = info.getStatus().name();
            if (!orderCode.equals(Long.valueOf(String.valueOf(info.getOrderCode()))) ||
                    payment.getAmount().compareTo(new BigDecimal(String.valueOf(info.getAmount()))) != 0)
                throw new IllegalStateException("Sai mã hoặc số tiền giao dịch");

            if ("PAID".equalsIgnoreCase(status)) {
                if (payment.getAmount().compareTo(new BigDecimal(String.valueOf(info.getAmountPaid()))) != 0 ||
                        new BigDecimal(String.valueOf(info.getAmountRemaining())).signum() != 0 ||
                        order.getOrderStatus() == OrderStatus.CANCELLED)
                    throw new IllegalStateException("Giao dịch cần đối soát thủ công");
                payment.setStatus(PaymentStatus.PAID);
                paymentRepository.save(payment);

                // Existing orders: payment confirmation must not change fulfilment status.

            } else if (("CANCELLED".equalsIgnoreCase(status) || "EXPIRED".equalsIgnoreCase(status)) && new BigDecimal(String.valueOf(info.getAmountPaid())).signum() == 0) {
                payment.setStatus(PaymentStatus.FAILED);
                paymentRepository.save(payment);

                // Existing orders: Admin decides whether to cancel and restore stock.
                return;

            } else {
                payment.setStatus(PaymentStatus.UNPAID);
                paymentRepository.save(payment);

                return;
            }

        } catch (NumberFormatException e) {
            throw new RuntimeException("Mã giao dịch PayOS không hợp lệ");
        } catch (Exception e) {
            throw new RuntimeException("Không thể kiểm tra trạng thái PayOS: " + e.getMessage());
        }
    }

    @Transactional
    public void cancelPayOSOrder(Long orderId) {
        // Never cancel from an untrusted browser callback alone.
        syncPaymentStatus(orderId);
    }
}
