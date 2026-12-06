package com.realnike.order.service;

import com.realnike.cart.entity.CartItem;
import com.realnike.cart.repository.CartItemRepository;
import com.realnike.order.dto.CheckoutRequest;
import com.realnike.order.dto.OrderResponse;
import com.realnike.order.entity.Order;
import com.realnike.order.entity.OrderItem;
import com.realnike.order.entity.Payment;
import com.realnike.order.enums.OrderStatus;
import com.realnike.order.enums.PaymentStatus;
import com.realnike.order.mapper.OrderMapper;
import com.realnike.order.repository.OrderRepository;
import com.realnike.order.repository.PaymentRepository;
import com.realnike.product.entity.ProductVariant;
import com.realnike.product.repository.ProductVariantRepository;
import com.realnike.promotion.PromotionService;
import com.realnike.review.ReviewRepository;
import com.realnike.user.dto.AddressResponse;
import com.realnike.user.entity.User;
import com.realnike.user.repository.UserRepository;
import com.realnike.user.service.AddressService;
import com.realnike.voucher.Voucher;
import com.realnike.voucher.VoucherService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;


import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class OrderService {

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;
    private final com.realnike.voucher.VoucherRepository voucherRepository;
    private final ReviewRepository reviewRepository;
    private final OrderRepository orderRepository;
    private final com.realnike.order.repository.PayOSDraftRepository draftRepository;
    private final PaymentRepository paymentRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductVariantRepository variantRepository;
    private final UserRepository userRepository;
    private final AddressService addressService;
    private final PromotionService promotionService;
    private final VoucherService voucherService;
    private final OrderMailService orderMailService;

    private static final BigDecimal SHIPPING_FEE = BigDecimal.ZERO;

    private OrderStatus resolveInitialOrderStatus(String paymentMethod) {
        return "PAYOS".equalsIgnoreCase(paymentMethod) ? OrderStatus.PENDING : isQrPayment(paymentMethod)
                ? OrderStatus.PROCESSING
                : OrderStatus.PENDING;
    }

    private boolean isQrPayment(String method) {
        if (method == null || method.isBlank()) {
            return false;
        }

        String value = method.trim().toUpperCase();
        return "PAYOS".equals(value) || "QR".equals(value);
    }

    public Long placeOrder(String email, CheckoutRequest request) {
        User user = userRepository.lockByEmail(email)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy user"));
        if (!"COD".equalsIgnoreCase(normalizePaymentMethod(request.getPaymentMethod())))
            throw new IllegalArgumentException("Hãy thanh toán QR ngay trên trang checkout.");
        if (draftRepository.findFirstByUserIdAndStateInOrderByCreatedAtDesc(user.getId(), List.of("CREATING","PENDING","REVIEW")).isPresent())
            throw new IllegalStateException("Bạn có giao dịch QR chưa kết thúc. Hãy kiểm tra hoặc hủy giao dịch trước.");

        List<CartItem> cartItems = cartItemRepository.findByUserId(user.getId());
        if (cartItems.isEmpty()) {
            throw new RuntimeException("Giỏ hàng đang trống");
        }

        AddressResponse address = resolveAddress(email, request.getAddressId());

        Order order = Order.builder()
                .user(user)
                .receiverName(address.getReceiverName())
                .receiverPhone(address.getPhone())
                .shippingAddress(address.getFullAddress())
                .orderStatus(resolveInitialOrderStatus(request.getPaymentMethod()))
                .shippingFee(SHIPPING_FEE)
                .discountAmount(BigDecimal.ZERO)
                .totalPrice(BigDecimal.ZERO)
                .orderCode(generateOrderCode())
                .build();

        buildItemsAndDecreaseStock(order, cartItems);
        applyVoucher(order, request.getVoucherCode());
        if(order.getVoucher()!=null){
            Voucher v=order.getVoucher();
            entityManager.refresh(v,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
            if(v.getUsageLimit()!=null && (v.getUsedCount()==null?0:v.getUsedCount())>=v.getUsageLimit()) throw new IllegalStateException("Voucher đã hết lượt sử dụng");
            v.setUsedCount((v.getUsedCount()==null?0:v.getUsedCount())+1);
        }
        order.setShippingFee(SHIPPING_FEE);

        order = orderRepository.save(order);
        createPayment(order, request.getPaymentMethod());

        cartItemRepository.deleteByUser(user);

        return order.getId();
    }

    public Long placeGuestOrder(String sessionId, CheckoutRequest request) {
        if (isQrPayment(request.getPaymentMethod())) throw new IllegalArgumentException("Vui lòng đăng nhập để thanh toán QR");
        List<CartItem> cartItems = cartItemRepository.findBySessionId(sessionId);
        if (cartItems.isEmpty()) {
            throw new RuntimeException("Giỏ hàng đang trống");
        }

        String guestName = trim(request.getGuestName());
        String guestEmail = trim(request.getGuestEmail());
        String guestPhone = trim(request.getGuestPhone());
        String guestAddress = trim(request.buildGuestFullAddress());

        validateGuestInfo(guestName, guestEmail, guestPhone, guestAddress);

        Order order = Order.builder()
                .receiverName(guestName)
                .receiverPhone(guestPhone)
                .shippingAddress(guestAddress)
                .guestName(guestName)
                .guestEmail(guestEmail)
                .guestPhone(guestPhone)
                .guestAddress(guestAddress)
                .orderStatus(resolveInitialOrderStatus(request.getPaymentMethod()))
                .shippingFee(SHIPPING_FEE)
                .discountAmount(BigDecimal.ZERO)
                .totalPrice(BigDecimal.ZERO)
                .orderCode(generateOrderCode())
                .build();

        buildItemsAndDecreaseStock(order, cartItems);

        order.setDiscountAmount(BigDecimal.ZERO);
        order.setShippingFee(SHIPPING_FEE);

        order = orderRepository.save(order);
        createPayment(order, request.getPaymentMethod());

        cartItemRepository.deleteBySessionId(sessionId);

        String method = request.getPaymentMethod() == null
                ? "COD"
                : request.getPaymentMethod().trim().toUpperCase();

        if ("COD".equals(method)) {
            orderMailService.sendGuestOrderDetail(order.getId());
        }

        return order.getId();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderDetail(Long orderId, String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy user"));

        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        if (order.getUser() == null || !order.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Bạn không có quyền xem đơn hàng này");
        }

        Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);
        return attachReviewStatus(
                OrderMapper.toResponse(order, payment)
        );
    }

    @Transactional(readOnly = true)
    public OrderResponse getGuestOrderDetail(Long orderId) {
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        if (order.getUser() != null) {
            throw new RuntimeException("Đây không phải đơn hàng khách vãng lai");
        }

        Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);
        return attachReviewStatus(
                OrderMapper.toResponse(order, payment)
        );
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersByUser(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy user"));

        return orderRepository.findByUserIdWithItems(user.getId())
                .stream()
                .map(order -> OrderMapper.toResponse(
                        order,
                        paymentRepository.findByOrderId(order.getId()).orElse(null)
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getGuestOrdersByEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new RuntimeException("Email không hợp lệ");
        }

        return orderRepository.findGuestOrdersWithItemsByEmail(email)
                .stream()
                .map(order -> attachReviewStatus(
                        OrderMapper.toResponse(
                                order,
                                paymentRepository.findByOrderId(order.getId()).orElse(null)
                        )
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getAllOrders(String status) {
        List<Order> orders;

        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            orders = orderRepository.findAll();
        } else {
            OrderStatus orderStatus = OrderStatus.valueOf(status.trim().toUpperCase());
            orders = orderRepository.findByOrderStatus(orderStatus);
        }

        return orders.stream()
                .map(order -> attachReviewStatus(
                        OrderMapper.toResponse(
                                order,
                                paymentRepository.findByOrderId(order.getId()).orElse(null)
                        )
                ))
                .toList();
    }

    public void markManualTransferWaitingConfirm(Long orderId, String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy user"));

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        if (order.getUser() == null || !order.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Bạn không có quyền xác nhận đơn này");
        }

        if (OrderStatus.CANCELLED.equals(order.getOrderStatus())) {
            throw new RuntimeException("Đơn hàng đã bị hủy");
        }

        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thanh toán"));

        if (PaymentStatus.PAID.equals(payment.getStatus())) {
            throw new RuntimeException("Đơn hàng đã thanh toán");
        }

        payment.setPaymentMethod("BANK_TRANSFER");
        payment.setStatus(PaymentStatus.UNPAID);
        paymentRepository.save(payment);
    }

    public void markPaid(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        if (OrderStatus.CANCELLED.equals(order.getOrderStatus())) {
            throw new RuntimeException("Không thể xác nhận thanh toán cho đơn đã hủy");
        }

        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thanh toán"));

        payment.setStatus(PaymentStatus.PAID);
        paymentRepository.save(payment);

        if (OrderStatus.PENDING.equals(order.getOrderStatus())) {
            order.setOrderStatus(OrderStatus.PROCESSING);
            orderRepository.save(order);
        }
    }

    public void markPayOSPaid(Long orderId) {
        markPaid(orderId);
    }

    public void markPaymentFailedAndCancel(Long orderId) {
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);

        if (payment != null && PaymentStatus.PAID.equals(payment.getStatus())) {
            throw new RuntimeException("Đơn đã thanh toán, không thể hủy bằng trạng thái thanh toán thất bại");
        }

        if (!OrderStatus.CANCELLED.equals(order.getOrderStatus())) {
            restoreStock(order);
            order.setOrderStatus(OrderStatus.CANCELLED);
            orderRepository.save(order);
        }

        if (payment != null) {
            payment.setStatus(PaymentStatus.FAILED);
            paymentRepository.save(payment);
        }
    }

    public void updateOrderStatus(Long orderId, OrderStatus newStatus) {
        // Fulfilment is controlled by Admin independently of payment confirmation.
        // Cancellation still requires the existing payment safety check.
        if (OrderStatus.CANCELLED.equals(newStatus)) {
            guardPayOSPending(orderId);
        } else {
            orderRepository.lockById(orderId).orElseThrow();
        }
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        OrderStatus currentStatus = order.getOrderStatus();

        if (currentStatus == newStatus) {
            return;
        }

        validateStatusTransition(currentStatus, newStatus);

        if (OrderStatus.CANCELLED.equals(newStatus)) {
            Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);
            if (payment != null && PaymentStatus.PAID.equals(payment.getStatus())) {
                throw new RuntimeException("Đơn đã thanh toán, không được hủy trực tiếp");
            }

            restoreStock(order);

            if (payment != null) {
                payment.setStatus(PaymentStatus.FAILED);
                paymentRepository.save(payment);
            }
        }

        order.setOrderStatus(newStatus);

        if (OrderStatus.DELIVERED.equals(newStatus)) {
            Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);

            if (payment != null && "COD".equalsIgnoreCase(payment.getPaymentMethod())) {
                payment.setStatus(PaymentStatus.PAID);
                paymentRepository.save(payment);
            }
        }

        orderRepository.save(order);
    }

    @Transactional
    public void cancelOrderByAdmin(Long orderId) {
        guardPayOSPending(orderId);
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        if (OrderStatus.DELIVERED.equals(order.getOrderStatus())
                || OrderStatus.CANCELLED.equals(order.getOrderStatus())) {
            throw new RuntimeException("Không thể hủy đơn hàng này");
        }

        Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);

        if (payment != null && PaymentStatus.PAID.equals(payment.getStatus())) {
            throw new RuntimeException("Đơn đã thanh toán, không thể hủy");
        }

        restoreStock(order);

        order.setOrderStatus(OrderStatus.CANCELLED);
        orderRepository.save(order);

        if (payment != null) {
            payment.setStatus(PaymentStatus.FAILED);
            paymentRepository.save(payment);
        }
    }

    @Transactional
    public void moveToNextStatus(Long orderId) {
        orderRepository.lockById(orderId).orElseThrow();
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        OrderStatus current = order.getOrderStatus();

        if (OrderStatus.CANCELLED.equals(current)) {
            throw new RuntimeException("Đơn đã hủy, không thể chuyển trạng thái");
        }

        if (OrderStatus.DELIVERED.equals(current)) {
            throw new RuntimeException("Đơn đã hoàn thành");
        }

        OrderStatus nextStatus;

        if (OrderStatus.PENDING.equals(current)) {
            nextStatus = OrderStatus.PROCESSING;
        } else if (OrderStatus.PROCESSING.equals(current)) {
            nextStatus = OrderStatus.SHIPPING;
        } else if (OrderStatus.SHIPPING.equals(current)) {
            nextStatus = OrderStatus.DELIVERED;
        } else {
            throw new RuntimeException("Trạng thái đơn không hợp lệ");
        }

        updateOrderStatus(orderId, nextStatus);
    }

    public record DraftLine(Long cartId, Long variantId, String name, String color, String size, BigDecimal price, int quantity) {}
    public record DraftSnapshot(String receiver, String phone, String address, BigDecimal total, BigDecimal shipping, BigDecimal discount, Long voucherId, List<DraftLine> lines) {}

    public DraftSnapshot snapshotPayOS(String email, CheckoutRequest request) {
        User user = userRepository.lockByEmail(email).orElseThrow();
        List<CartItem> cart = cartItemRepository.findByUserId(user.getId());
        if (cart.isEmpty()) throw new IllegalArgumentException("Giỏ hàng đang trống");
        AddressResponse address = resolveAddress(email, request.getAddressId());
        Order quote = Order.builder().user(user).shippingFee(SHIPPING_FEE).discountAmount(BigDecimal.ZERO).build();
        buildItems(quote, cart, false);
        applyVoucher(quote, request.getVoucherCode());
        List<DraftLine> lines = new java.util.ArrayList<>();
        for (OrderItem item : quote.getOrderItems()) {
            CartItem source = cart.stream().filter(c -> c.getProductVariant().getId().equals(item.getProductVariant().getId())).findFirst().orElseThrow();
            lines.add(new DraftLine(source.getId(), item.getProductVariant().getId(), item.getProductName(), item.getColor(), item.getSize(), item.getPrice(), item.getQuantity()));
        }
        return new DraftSnapshot(address.getReceiverName(), address.getPhone(), address.getFullAddress(), quote.getTotalPrice(), quote.getShippingFee(), quote.getDiscountAmount(), quote.getVoucher()==null?null:quote.getVoucher().getId(), lines);
    }

    // Called only from the verified PayOS draft service, in the same transaction as draft finalization.
    // Null means payment received but stock/voucher requires manual reconciliation; no stock was modified.
    public Long completePaidDraft(com.realnike.order.entity.PayOSDraft draft, DraftSnapshot snap) {
        User user = userRepository.findById(draft.getUserId()).orElse(null);
        if (user == null) return null;
        user = userRepository.lockByEmail(user.getEmail()).orElseThrow();
        java.util.Map<Long,ProductVariant> locked = new java.util.LinkedHashMap<>();
        for (DraftLine line : snap.lines().stream().sorted(java.util.Comparator.comparing(DraftLine::variantId)).toList()) {
            ProductVariant v = variantRepository.lockById(line.variantId()).orElse(null);
            if(v != null) entityManager.refresh(v, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
            if (v == null || !"ACTIVE".equalsIgnoreCase(v.getProduct().getStatus()) || !"ACTIVE".equalsIgnoreCase(v.getStatus()) || v.getStockQuantity()==null || v.getStockQuantity()<line.quantity()) return null;
            locked.put(line.variantId(),v);
        }
        // Snapshot price is honoured. Do not recalculate a paid transaction at current prices.
        Voucher voucher = null;
        if (snap.voucherId()!=null) {
            voucher = voucherRepository.findById(snap.voucherId()).orElse(null);
            if(voucher==null) return null;
            entityManager.refresh(voucher,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
            if(voucher.getUsageLimit()!=null && (voucher.getUsedCount()==null?0:voucher.getUsedCount())>=voucher.getUsageLimit()) return null;
            if (orderRepository.existsByUserIdAndVoucherId(user.getId(),snap.voucherId())) return null;
        }
        Order order = Order.builder().user(user).receiverName(snap.receiver()).receiverPhone(snap.phone())
                .shippingAddress(snap.address()).orderStatus(OrderStatus.PROCESSING).orderCode(draft.getCode())
                .totalPrice(snap.total()).shippingFee(snap.shipping()).discountAmount(snap.discount()).voucher(voucher).build();
        for(DraftLine line : snap.lines()) {
            ProductVariant v=locked.get(line.variantId());
            order.addOrderItem(OrderItem.builder().productVariant(v).productName(line.name()).price(line.price()).quantity(line.quantity()).color(line.color()).size(line.size()).build());
            v.setStockQuantity(v.getStockQuantity()-line.quantity());
        }
        if(voucher!=null) voucher.setUsedCount((voucher.getUsedCount()==null?0:voucher.getUsedCount())+1);
        order=orderRepository.save(order);
        Payment payment=Payment.builder().order(order).paymentMethod("PAYOS").amount(draft.getAmount()).status(PaymentStatus.PAID)
                .transactionCode(String.valueOf(draft.getCode())).checkoutUrl(draft.getCheckoutUrl()).qrCode(draft.getQrCode()).build();
        paymentRepository.save(payment);
        order.setPayment(payment);
        // Remove only purchased quantities, never clear unrelated items added after QR creation.
        for(DraftLine line:snap.lines()) {
            CartItem item=cartItemRepository.findById(line.cartId()).orElse(null);
            if(item!=null && item.getUser()!=null && user.getId().equals(item.getUser().getId()) && line.variantId().equals(item.getProductVariant().getId())) {
                if(item.getQuantity()<=line.quantity()) cartItemRepository.delete(item);
                else item.setQuantity(item.getQuantity()-line.quantity());
            }
        }
        return order.getId();
    }

    private void buildItemsAndDecreaseStock(Order order, List<CartItem> cartItems) { buildItems(order,cartItems,true); }
    private void buildItems(Order order, List<CartItem> cartItems, boolean decrease) {
        BigDecimal total = BigDecimal.ZERO;

        for (CartItem cartItem : cartItems.stream().sorted(java.util.Comparator.comparing(c -> c.getProductVariant().getId())).toList()) {
            ProductVariant variant = variantRepository.lockById(cartItem.getProductVariant().getId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy biến thể sản phẩm"));

            entityManager.refresh(variant, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
            if (!"ACTIVE".equalsIgnoreCase(variant.getStatus()) || !"ACTIVE".equalsIgnoreCase(variant.getProduct().getStatus())) {
                throw new RuntimeException("Sản phẩm đã ngừng bán");
            }

            Integer qty = cartItem.getQuantity();
            if (qty == null || qty <= 0) {
                throw new RuntimeException("Số lượng sản phẩm không hợp lệ");
            }

            if (variant.getStockQuantity() == null || variant.getStockQuantity() < qty) {
                throw new RuntimeException("Sản phẩm " + variant.getProduct().getName() + " không đủ tồn kho");
            }

            Long categoryId = variant.getProduct().getCategory() != null
                    ? variant.getProduct().getCategory().getId()
                    : null;

            BigDecimal finalPrice = promotionService.calculateProductPrice(variant.getProduct(), variant.getPrice());

            OrderItem orderItem = OrderItem.builder()
                    .order(order)
                    .productVariant(variant)
                    .productName(variant.getProduct().getName())
                    .price(finalPrice)
                    .quantity(qty)
                    .color(variant.getColor() != null ? variant.getColor().getColorName() : null)
                    .size(variant.getSize() != null ? variant.getSize().getSizeName() : null)
                    .build();

            order.addOrderItem(orderItem);

            if (decrease) { variant.setStockQuantity(variant.getStockQuantity() - qty); variantRepository.save(variant); }

            total = total.add(finalPrice.multiply(BigDecimal.valueOf(qty)));
        }

        order.setTotalPrice(total);
    }

    private void applyVoucher(Order order, String voucherCode) {
        BigDecimal total = order.getTotalPrice() != null
                ? order.getTotalPrice()
                : BigDecimal.ZERO;

        if (voucherCode == null || voucherCode.isBlank()) {
            order.setDiscountAmount(BigDecimal.ZERO);
            order.setVoucher(null);
            order.setShippingFee(SHIPPING_FEE);
            return;
        }

        Voucher voucher = voucherService.getValidVoucher(voucherCode, total);

        if (order.getUser() != null
                && orderRepository.existsByUserIdAndVoucherId(
                order.getUser().getId(),
                voucher.getId()
        )) {
            throw new RuntimeException("Bạn đã sử dụng voucher này rồi");
        }

        BigDecimal discount = voucherService.calculateDiscount(voucherCode, total);

        if (discount == null) {
            discount = BigDecimal.ZERO;
        }

        if (discount.compareTo(total) > 0) {
            discount = total;
        }

        order.setVoucher(voucher);
        order.setDiscountAmount(discount);
        order.setShippingFee(SHIPPING_FEE);
    }

    private void createPayment(Order order, String method) {
        String paymentMethod = normalizePaymentMethod(method);

        BigDecimal total = order.getTotalPrice() != null ? order.getTotalPrice() : BigDecimal.ZERO;
        BigDecimal ship = order.getShippingFee() != null ? order.getShippingFee() : BigDecimal.ZERO;
        BigDecimal discount = order.getDiscountAmount() != null ? order.getDiscountAmount() : BigDecimal.ZERO;

        BigDecimal finalAmount = total.add(ship).subtract(discount);

        if ("PAYOS".equals(paymentMethod)) {
            if (finalAmount.signum() <= 0) throw new IllegalArgumentException("Đơn hàng 0 đồng không thể thanh toán qua PayOS. Vui lòng chọn phương thức khác hoặc kiểm tra giá sản phẩm.");
            try { finalAmount.longValueExact(); } catch (ArithmeticException e) { throw new IllegalArgumentException("Số tiền PayOS phải là số nguyên VND"); }
        }
        Payment payment = Payment.builder()
                .order(order)
                .paymentMethod(paymentMethod)
                .amount(finalAmount)
                .status(PaymentStatus.UNPAID)
                .build();

        paymentRepository.save(payment);
        order.setPayment(payment);
    }

    private void restoreStock(Order order) {
        if (order.getOrderItems() == null) return;

        for (OrderItem item : order.getOrderItems()) {
            if (item.getProductVariant() == null || item.getQuantity() == null) {
                continue;
            }

            ProductVariant variant = variantRepository.lockById(item.getProductVariant().getId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy biến thể khi hoàn kho"));

            entityManager.refresh(variant, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
            variant.setStockQuantity(variant.getStockQuantity() + item.getQuantity());
            variantRepository.save(variant);
        }
    }

    private AddressResponse resolveAddress(String email, Long addressId) {
        List<AddressResponse> addresses = addressService.getMyAddresses(email);

        if (addresses.isEmpty()) {
            throw new RuntimeException("Bạn chưa có địa chỉ giao hàng");
        }

        if (addressId != null) {
            return addresses.stream()
                    .filter(address -> addressId.equals(address.getId()))
                    .findFirst()
                    .orElseThrow(() -> new RuntimeException("Địa chỉ giao hàng không hợp lệ"));
        }

        return addresses.stream()
                .filter(address -> Boolean.TRUE.equals(address.getIsDefault()))
                .findFirst()
                .orElse(addresses.get(0));
    }

    private void validateGuestInfo(String name, String email, String phone, String address) {
        if (name == null || name.isBlank()) {
            throw new RuntimeException("Tên người nhận không được để trống");
        }

        if (email == null || email.isBlank()) {
            throw new RuntimeException("Email không được để trống");
        }

        if (phone == null || phone.isBlank()) {
            throw new RuntimeException("Số điện thoại không được để trống");
        }

        if (address == null || address.isBlank()) {
            throw new RuntimeException("Địa chỉ giao hàng không được để trống");
        }
    }

    private void validateStatusTransition(OrderStatus current, OrderStatus next) {
        if (OrderStatus.CANCELLED.equals(current)) {
            throw new RuntimeException("Đơn đã hủy, không thể cập nhật");
        }

        if (OrderStatus.DELIVERED.equals(current)) {
            throw new RuntimeException("Đơn đã giao, không thể cập nhật");
        }

        if (OrderStatus.PENDING.equals(current)
                && !(OrderStatus.PROCESSING.equals(next) || OrderStatus.CANCELLED.equals(next))) {
            throw new RuntimeException("PENDING chỉ được chuyển sang PROCESSING hoặc CANCELLED");
        }

        if (OrderStatus.PROCESSING.equals(current)
                && !(OrderStatus.SHIPPING.equals(next) || OrderStatus.CANCELLED.equals(next))) {
            throw new RuntimeException("PROCESSING chỉ được chuyển sang SHIPPING hoặc CANCELLED");
        }

        if (OrderStatus.SHIPPING.equals(current)
                && !OrderStatus.DELIVERED.equals(next)) {
            throw new RuntimeException("SHIPPING chỉ được chuyển sang DELIVERED");
        }
    }

    private String normalizePaymentMethod(String method) {
        if (method == null || method.isBlank()) {
            return "COD";
        }

        String value = method.trim().toUpperCase();

        return switch (value) {
            case "COD", "PAYOS", "BANK_TRANSFER", "QR" -> value;
            default -> throw new RuntimeException("Phương thức thanh toán không hợp lệ");
        };
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }


    @Transactional(readOnly = true)
    public OrderResponse getAdminOrderDetail(Long orderId) {
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);
        return attachReviewStatus(
                OrderMapper.toResponse(order, payment)
        );
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> getMyOrdersPage(String email, int page, int size) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy user"));

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));

        return orderRepository.findByUserIdOrderByIdDesc(user.getId(), pageable)
                .map(order -> OrderMapper.toResponse(
                        order,
                        paymentRepository.findByOrderId(order.getId()).orElse(null)
                ));
    }


    @Transactional
    public void cancelOrder(Long orderId, String email) {
        guardPayOSPending(orderId);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy user"));

        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));

        if (order.getUser() == null || !order.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Bạn không có quyền hủy đơn hàng này");
        }

        if (!OrderStatus.PENDING.equals(order.getOrderStatus())) {
            throw new RuntimeException("Chỉ có thể hủy đơn đang chờ xác nhận");
        }

        Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);

        if (payment != null && PaymentStatus.PAID.equals(payment.getStatus())) {
            throw new RuntimeException("Đơn hàng đã thanh toán, không thể hủy");
        }

        restoreStock(order);

        order.setOrderStatus(OrderStatus.CANCELLED);
        orderRepository.save(order);

        if (payment != null) {
            payment.setStatus(PaymentStatus.FAILED);
            paymentRepository.save(payment);
        }
    }

    private void guardPayOSPending(Long orderId) {
        orderRepository.lockById(orderId).orElseThrow();
        Payment payment = paymentRepository.findByOrderId(orderId).orElse(null);
        if (payment != null && "PAYOS".equals(payment.getPaymentMethod()) && payment.getStatus() == PaymentStatus.UNPAID)
            throw new RuntimeException("Đơn PayOS đang chờ đối soát. Hãy hủy trên trang PayOS hoặc chờ xác nhận thanh toán.");
    }

    private OrderResponse attachReviewStatus(OrderResponse response) {
        if (response == null || response.getItems() == null) {
            return response;
        }

        response.getItems().forEach(item ->
                item.setReviewed(
                        reviewRepository.existsByOrderItemId(item.getId())
                )
        );

        return response;
    }

    private Long generateOrderCode() {
        return System.currentTimeMillis() + (long) (Math.random() * 1000);
    }
}