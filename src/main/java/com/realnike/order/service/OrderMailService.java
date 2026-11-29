package com.realnike.order.service;

import com.realnike.order.entity.Order;
import com.realnike.order.entity.OrderItem;
import com.realnike.order.entity.Payment;
import com.realnike.order.repository.OrderRepository;
import com.realnike.order.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OrderMailService {

    private final JavaMailSender mailSender;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;

    public void sendGuestOrderDetail(Long orderId) {
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        if (order.getGuestEmail() == null || order.getGuestEmail().isBlank()) {
            return;
        }

        Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);

        StringBuilder body = new StringBuilder();
        body.append("Cảm ơn bạn đã mua hàng tại Adidos.\n\n");
        body.append("Mã đơn hàng: #").append(order.getId()).append("\n");
        body.append("Người nhận: ").append(order.getReceiverName()).append("\n");
        body.append("SĐT: ").append(order.getReceiverPhone()).append("\n");
        body.append("Địa chỉ: ").append(order.getShippingAddress()).append("\n\n");

        body.append("Chi tiết sản phẩm:\n");

        for (OrderItem item : order.getOrderItems()) {
            body.append("- ")
                    .append(item.getProductName())
                    .append(" | Màu: ").append(item.getColor())
                    .append(" | Size: ").append(item.getSize())
                    .append(" | SL: ").append(item.getQuantity())
                    .append(" | Giá: ").append(item.getPrice())
                    .append("\n");
        }

        body.append("\nTạm tính: ").append(order.getTotalPrice()).append("đ");
        body.append("\nPhí ship: ").append(order.getShippingFee()).append("đ");
        body.append("\nGiảm giá: ").append(order.getDiscountAmount()).append("đ");

        if (payment != null) {
            body.append("\nTổng thanh toán: ").append(payment.getAmount()).append("đ");
            body.append("\nPhương thức thanh toán: ").append(payment.getPaymentMethod());
            body.append("\nTrạng thái thanh toán: ").append(payment.getStatus());
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(order.getGuestEmail());
        message.setSubject("Chi tiết đơn hàng #" + order.getId() + " - Adidos");
        message.setText(body.toString());

        mailSender.send(message);
    }
}