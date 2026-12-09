package com.example.bookstore.service;

import com.example.bookstore.dto.AdminOrderResponse;
import com.example.bookstore.dto.AddressResponse;
import com.example.bookstore.dto.CreateOrderRequest;
import com.example.bookstore.dto.OrderDetailResponse;
import com.example.bookstore.dto.OrderResponse;
import com.example.bookstore.dto.UpdateOrderStatusRequest;
import com.example.bookstore.dto.UserResponse;
import com.example.bookstore.entity.Address;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.Cart;
import com.example.bookstore.entity.CartItem;
import com.example.bookstore.entity.Order;
import com.example.bookstore.entity.OrderDetail;
import com.example.bookstore.entity.User;
import com.example.bookstore.entity.Voucher;
import com.example.bookstore.exception.BadRequestException;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.example.bookstore.exception.VoucherInvalidException;
import com.example.bookstore.repository.AddressRepository;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.CartRepository;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@ApplicationScoped
public class OrderService {

    private static final Logger LOG = Logger.getLogger(OrderService.class);
    private static final BigDecimal DEFAULT_SHIPPING_FEE = new BigDecimal("30000.00");

    private static final String ORDER_STATUS_PENDING = "PENDING";
    private static final String ORDER_STATUS_CONFIRMED = "CONFIRMED";
    private static final String ORDER_STATUS_PAID = "PAID";
    private static final String ORDER_STATUS_PACKING = "PACKING";
    private static final String ORDER_STATUS_SHIPPING = "SHIPPING";
    private static final String ORDER_STATUS_DELIVERED = "DELIVERED";
    private static final String ORDER_STATUS_COMPLETED = "COMPLETED";
    private static final String ORDER_STATUS_CANCELLED = "CANCELLED";
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private static final Set<String> VALID_STATUSES = Set.of(
            ORDER_STATUS_PENDING,
            ORDER_STATUS_CONFIRMED,
            ORDER_STATUS_PAID,
            ORDER_STATUS_PACKING,
            ORDER_STATUS_SHIPPING,
            ORDER_STATUS_DELIVERED,
            ORDER_STATUS_COMPLETED,
            ORDER_STATUS_CANCELLED
    );

    private static final Set<String> SOLD_COUNTED_STATUSES = Set.of(
            ORDER_STATUS_CONFIRMED,
            ORDER_STATUS_PAID,
            ORDER_STATUS_PACKING,
            ORDER_STATUS_SHIPPING
    );

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            ORDER_STATUS_PENDING, Set.of(ORDER_STATUS_CONFIRMED, ORDER_STATUS_CANCELLED),
            ORDER_STATUS_CONFIRMED, Set.of(ORDER_STATUS_PACKING, ORDER_STATUS_SHIPPING, ORDER_STATUS_DELIVERED, ORDER_STATUS_COMPLETED, ORDER_STATUS_CANCELLED),
            ORDER_STATUS_PAID, Set.of(ORDER_STATUS_CONFIRMED, ORDER_STATUS_PACKING, ORDER_STATUS_SHIPPING, ORDER_STATUS_DELIVERED, ORDER_STATUS_COMPLETED, ORDER_STATUS_CANCELLED),
            ORDER_STATUS_PACKING, Set.of(ORDER_STATUS_SHIPPING, ORDER_STATUS_DELIVERED, ORDER_STATUS_COMPLETED, ORDER_STATUS_CANCELLED),
            ORDER_STATUS_SHIPPING, Set.of(ORDER_STATUS_DELIVERED, ORDER_STATUS_COMPLETED, ORDER_STATUS_CANCELLED),
            ORDER_STATUS_DELIVERED, Set.of(ORDER_STATUS_COMPLETED),
            ORDER_STATUS_COMPLETED, Set.of(),
            ORDER_STATUS_CANCELLED, Set.of()
    );

    private final OrderRepository orderRepository;
    private final CartRepository cartRepository;
    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final BookRepository bookRepository;
    private final VoucherService voucherService;

    public OrderService(
            OrderRepository orderRepository,
            CartRepository cartRepository,
            UserRepository userRepository,
            AddressRepository addressRepository,
            BookRepository bookRepository,
            VoucherService voucherService
    ) {
        this.orderRepository = orderRepository;
        this.cartRepository = cartRepository;
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
        this.bookRepository = bookRepository;
        this.voucherService = voucherService;
    }

    private record ResolvedOrderLine(Book book, int quantity) {
    }

    @Transactional
    public OrderResponse createOrder(Long userId, CreateOrderRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Address address = addressRepository.findByAddressIdAndUserUserId(request.getAddressId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found"));

        boolean hasExplicitItems = request.getItems() != null && !request.getItems().isEmpty();
        Cart cart = null;
        List<ResolvedOrderLine> resolvedLines;

        if (hasExplicitItems) {
            Map<Long, Integer> requestedQuantities = new TreeMap<>();
            for (CreateOrderRequest.OrderItemRequest item : request.getItems()) {
                if (item == null || item.getBookId() == null) {
                    throw new BadRequestException("Invalid book in order request");
                }
                Integer qty = item.getQuantity();
                if (qty == null || qty <= 0) {
                    throw new BadRequestException("Invalid quantity for bookId: " + item.getBookId());
                }
                requestedQuantities.merge(item.getBookId(), qty, Integer::sum);
            }

            resolvedLines = new ArrayList<>();
            for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
                Book book = bookRepository.findByBookId(entry.getKey())
                        .orElseThrow(() -> new ResourceNotFoundException("Book not found: " + entry.getKey()));
                resolvedLines.add(new ResolvedOrderLine(book, entry.getValue()));
            }
            cart = cartRepository.findFirstByUserUserIdOrderByCreatedAtDesc(userId).orElse(null);
        } else {
            cart = cartRepository.findFirstByUserUserIdOrderByCreatedAtDesc(userId)
                    .orElseThrow(() -> new BadRequestException("Cart is empty"));

            List<CartItem> cartItems = List.copyOf(cart.getItems());
            if (cartItems.isEmpty()) {
                throw new BadRequestException("Cart is empty");
            }

            resolvedLines = new ArrayList<>();
            for (CartItem cartItem : cartItems) {
                Book book = cartItem.getBook();
                if (book == null || book.getBookId() == null) {
                    throw new BadRequestException("Invalid book in cart");
                }
                Integer qty = cartItem.getQuantity();
                if (qty == null || qty <= 0) {
                    throw new BadRequestException("Invalid quantity for book: " + book.getTitle());
                }
                resolvedLines.add(new ResolvedOrderLine(book, qty));
            }
        }

        BigDecimal itemsTotal = calculateOrderLinesTotal(resolvedLines);
        Voucher voucher = resolveVoucher(request.getVoucherCode(), itemsTotal);
        BigDecimal discountAmount = calculateDiscount(voucher, itemsTotal);
        BigDecimal shippingFee = calculateShippingFee(itemsTotal);
        BigDecimal totalAmount = itemsTotal.subtract(discountAmount).add(shippingFee);
        LocalDateTime now = LocalDateTime.now();
        String paymentMethod = (request.getPaymentMethod() == null || request.getPaymentMethod().isBlank())
                ? "COD"
                : request.getPaymentMethod().trim().toUpperCase(Locale.ROOT);

        Order order = Order.builder()
                .user(user)
                .address(address)
                .voucher(voucher)
                .totalAmount(totalAmount)
                .discountAmount(discountAmount)
                .shippingFee(shippingFee)
                .status(ORDER_STATUS_PENDING)
                .paymentMethod(paymentMethod)
                .createdAt(now)
                .updatedAt(now)
                .build();

        Map<Long, Integer> quantitiesByBookId = new TreeMap<>();
        Map<Long, String> titlesByBookId = new HashMap<>();
        for (ResolvedOrderLine line : resolvedLines) {
            Book book = line.book();
            quantitiesByBookId.merge(book.getBookId(), line.quantity(), Integer::sum);
            titlesByBookId.putIfAbsent(book.getBookId(), book.getTitle());
        }

        for (Map.Entry<Long, Integer> entry : quantitiesByBookId.entrySet()) {
            int deducted = bookRepository.deductStock(entry.getKey(), entry.getValue());
            if (deducted == 0) {
                throw new BadRequestException("Not enough stock for book: " + titlesByBookId.get(entry.getKey()));
            }
        }

        for (ResolvedOrderLine line : resolvedLines) {
            Book book = line.book();
            BigDecimal actualPrice = calculateActualPrice(book);
            OrderDetail orderDetail = OrderDetail.builder()
                    .order(order)
                    .book(book)
                    .quantity(line.quantity())
                    .unitPrice(actualPrice)
                    .subtotal(actualPrice.multiply(BigDecimal.valueOf(line.quantity())))
                    .build();
            order.getOrderDetails().add(orderDetail);
        }

        if (voucher != null) {
            voucherService.claimVoucherUsage(voucher.getVoucherId());
        }

        if (cart != null) {
            if (hasExplicitItems) {
                Set<Long> orderedBookIds = quantitiesByBookId.keySet();
                cart.getItems().removeIf(item ->
                        item.getBook() != null && orderedBookIds.contains(item.getBook().getBookId()));
            } else {
                cart.getItems().clear();
            }
        }

        Order savedOrder = orderRepository.save(order);
        LOG.infof("Created orderId=%d userId=%d paymentMethod=%s totalAmount=%s",
                savedOrder.getOrderId(), userId, paymentMethod, totalAmount);
        return toOrderResponse(savedOrder, itemsTotal);
    }

    // Admin methods
    @Transactional
    public List<OrderResponse> getOrdersByUserId(Long userId) {
        return orderRepository.findByUserUserIdOrderByCreatedAtDesc(userId).stream()
                .map(order -> toOrderResponse(order, calculateOrderDetailsTotal(order.getOrderDetails())))
                .toList();
    }

    @Transactional
    public OrderResponse getOrderById(Long orderId, Long userId, boolean isAdmin) {
        Order order = isAdmin
                ? orderRepository.findByIdAndNotDeleted(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"))
                : orderRepository.findByOrderIdAndUserUserId(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        return toOrderResponse(order, calculateOrderDetailsTotal(order.getOrderDetails()));
    }

    @Transactional
    public Page<AdminOrderResponse> getAllOrders(String keyword, Pageable pageable) {
        // Gọi hàm findAllActive và truyền keyword xuống cho nó dò tìm
        return orderRepository.findAllActive(keyword, pageable)
                .map(this::toAdminOrderResponse);
    }

    @Transactional
    public OrderResponse cancelOrder(Long orderId, Long userId, boolean isAdmin) {
        Order order = isAdmin
                ? orderRepository.lockByIdAndNotDeleted(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"))
                : orderRepository.lockOwnedOrder(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (!ORDER_STATUS_PENDING.equalsIgnoreCase(order.getStatus())) {
            throw new BadRequestException("Only pending orders can be cancelled");
        }

        restoreOrderStock(order);
        releaseOrderVoucher(order);

        order.setStatus(ORDER_STATUS_CANCELLED);
        order.setUpdatedAt(LocalDateTime.now());

        Order updatedOrder = orderRepository.save(order);
        LOG.infof("Cancelled orderId=%d by userId=%d isAdmin=%s", orderId, userId, isAdmin);
        return toOrderResponse(updatedOrder, calculateOrderDetailsTotal(updatedOrder.getOrderDetails()));
    }

    @Transactional
    public AdminOrderResponse updateOrderStatus(Long orderId, UpdateOrderStatusRequest request) {
        Order order = orderRepository.lockByIdAndNotDeleted(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        String oldStatus = order.getStatus() == null ? ORDER_STATUS_PENDING : order.getStatus().trim().toUpperCase(Locale.ROOT);
        String newStatus = request.getStatus() == null ? "" : request.getStatus().trim().toUpperCase(Locale.ROOT);

        if (!VALID_STATUSES.contains(newStatus)) {
            throw new BadRequestException("Invalid order status: " + request.getStatus());
        }
        if (oldStatus.equals(newStatus)) {
            return toAdminOrderResponse(order);
        }
        Set<String> allowedNext = ALLOWED_TRANSITIONS.getOrDefault(oldStatus, Set.of());
        if (!allowedNext.contains(newStatus)) {
            throw new BadRequestException("Invalid order status transition from " + oldStatus + " to " + newStatus);
        }

        if (ORDER_STATUS_PENDING.equals(oldStatus) && ORDER_STATUS_CONFIRMED.equals(newStatus)) {
            incrementOrderSold(order);
        } else if (ORDER_STATUS_CANCELLED.equals(newStatus)) {
            restoreOrderStock(order);
            if (SOLD_COUNTED_STATUSES.contains(oldStatus)) {
                decrementOrderSold(order);
            }
            releaseOrderVoucher(order);
        }

        order.setStatus(newStatus);
        order.setUpdatedAt(LocalDateTime.now());

        Order updatedOrder = orderRepository.save(order);
        LOG.infof("Updated orderId=%d status %s -> %s", orderId, oldStatus, newStatus);
        return toAdminOrderResponse(updatedOrder);
    }

    private BigDecimal calculateShippingFee(BigDecimal itemsTotal) {
        if (itemsTotal == null || itemsTotal.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        return DEFAULT_SHIPPING_FEE;
    }

    private Map<Long, Integer> aggregateOrderQuantities(Order order) {
        Map<Long, Integer> quantities = new TreeMap<>();
        if (order.getOrderDetails() == null) {
            return quantities;
        }
        for (OrderDetail detail : order.getOrderDetails()) {
            if (detail == null || detail.getBook() == null || detail.getBook().getBookId() == null) {
                continue;
            }
            int qty = detail.getQuantity() == null ? 0 : detail.getQuantity();
            if (qty > 0) {
                quantities.merge(detail.getBook().getBookId(), qty, Integer::sum);
            }
        }
        return quantities;
    }

    private void restoreOrderStock(Order order) {
        for (Map.Entry<Long, Integer> entry : aggregateOrderQuantities(order).entrySet()) {
            bookRepository.restoreStock(entry.getKey(), entry.getValue());
        }
    }

    private void incrementOrderSold(Order order) {
        for (Map.Entry<Long, Integer> entry : aggregateOrderQuantities(order).entrySet()) {
            bookRepository.incrementSold(entry.getKey(), entry.getValue());
        }
    }

    private void decrementOrderSold(Order order) {
        for (Map.Entry<Long, Integer> entry : aggregateOrderQuantities(order).entrySet()) {
            bookRepository.decrementSold(entry.getKey(), entry.getValue());
        }
    }

    private void releaseOrderVoucher(Order order) {
        if (order.getVoucher() != null && order.getVoucher().getVoucherId() != null) {
            voucherService.releaseVoucherUsage(order.getVoucher().getVoucherId());
        }
    }

    private BigDecimal calculateOrderLinesTotal(List<ResolvedOrderLine> lines) {
        return lines.stream()
                .map(line -> calculateActualPrice(line.book()).multiply(BigDecimal.valueOf(line.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal calculateOrderDetailsTotal(List<OrderDetail> orderDetails) {
        return orderDetails.stream()
                .map(detail -> detail.getUnitPrice() == null ? calculateActualPrice(detail.getBook()).multiply(BigDecimal.valueOf(detail.getQuantity())) : detail.getUnitPrice().multiply(BigDecimal.valueOf(detail.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal calculateActualPrice(Book book) {
        int discountPercent = book.getDiscountPercent() == null ? 0 : book.getDiscountPercent();
        if (discountPercent <= 0) {
            return book.getPrice();
        }

        BigDecimal discountRate = BigDecimal.valueOf(discountPercent)
                .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
        return book.getPrice().multiply(BigDecimal.ONE.subtract(discountRate))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private Voucher resolveVoucher(String voucherCode, BigDecimal itemsTotal) {
        if (voucherCode == null || voucherCode.isBlank()) {
            return null;
        }
        return voucherService.validateVoucher(voucherCode.trim(), itemsTotal);
    }

    private BigDecimal calculateDiscount(Voucher voucher, BigDecimal itemsTotal) {
        if (voucher == null) {
            return BigDecimal.ZERO;
        }

        BigDecimal discount;
        String discountType = voucher.getDiscountType();
        if ("PERCENT".equalsIgnoreCase(discountType) || "PERCENTAGE".equalsIgnoreCase(discountType)) {
            discount = itemsTotal.multiply(voucher.getDiscountValue()).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        } else if ("FIXED".equalsIgnoreCase(discountType) || "AMOUNT".equalsIgnoreCase(discountType)) {
            discount = voucher.getDiscountValue();
        } else {
            throw new VoucherInvalidException("Unsupported voucher discount type");
        }

        if (voucher.getMaxDiscountAmount() != null && discount.compareTo(voucher.getMaxDiscountAmount()) > 0) {
            discount = voucher.getMaxDiscountAmount();
        }
        if (discount.compareTo(itemsTotal) > 0) {
            discount = itemsTotal;
        }
        return discount;
    }

    private OrderResponse toOrderResponse(Order order, BigDecimal itemsTotal) {
        return OrderResponse.builder()
                .orderId(order.getOrderId())
                .addressId(order.getAddress().getAddressId())
                .voucherCode(order.getVoucher() == null ? null : order.getVoucher().getCode())
                .itemsTotal(itemsTotal)
                .discountAmount(order.getDiscountAmount())
                .shippingFee(order.getShippingFee())
                .totalAmount(order.getTotalAmount())
                .paymentMethod(order.getPaymentMethod())
                .status(order.getStatus())
                .createdAt(order.getCreatedAt())
                .orderDetails(order.getOrderDetails().stream().map(this::toOrderDetailResponse).toList())
                .build();
    }

    private AdminOrderResponse toAdminOrderResponse(Order order) {
        return AdminOrderResponse.builder()
                .orderId(order.getOrderId())
                .user(toUserResponse(order.getUser()))
                .address(toAddressResponse(order.getAddress()))
                .totalAmount(order.getTotalAmount())
                .discountAmount(order.getDiscountAmount())
                .shippingFee(order.getShippingFee())
                .status(order.getStatus())
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .build();
    }

    private UserResponse toUserResponse(User user) {
        return UserResponse.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .email(user.getEmail())
                .phone(user.getPhone())
                .fullName(user.getFullName())
                .avatar(user.getAvatar())
                .role(user.getRole())
                .status(user.getStatus())
                .build();
    }

    private AddressResponse toAddressResponse(Address address) {
        return AddressResponse.builder()
                .addressId(address.getAddressId())
                .receiverName(address.getReceiverName())
                .phone(address.getPhone())
                .province(address.getProvince())
                .district(address.getDistrict())
                .ward(address.getWard())
                .detailAddress(address.getDetailAddress())
                .isDefault(address.getIsDefault())
                .build();
    }

    private OrderDetailResponse toOrderDetailResponse(OrderDetail orderDetail) {
        Book book = orderDetail.getBook();
        return OrderDetailResponse.builder()
                .detailId(orderDetail.getDetailId())
                .bookId(book.getBookId())
                .title(book.getTitle())
                .coverImage(book.getCoverImage())
                .quantity(orderDetail.getQuantity())
                .paymentMethod(orderDetail.getOrder() != null ? orderDetail.getOrder().getPaymentMethod() : null)
                .unitPrice(orderDetail.getUnitPrice())
                .subtotal(orderDetail.getSubtotal())
                .build();
    }
}
