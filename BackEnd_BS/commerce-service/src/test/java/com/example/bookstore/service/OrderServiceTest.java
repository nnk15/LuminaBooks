package com.example.bookstore.service;

import com.example.bookstore.dto.AdminOrderResponse;
import com.example.bookstore.dto.CreateOrderRequest;
import com.example.bookstore.dto.OrderResponse;
import com.example.bookstore.dto.UpdateOrderStatusRequest;
import com.example.bookstore.entity.Address;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.Cart;
import com.example.bookstore.entity.CartItem;
import com.example.bookstore.entity.Order;
import com.example.bookstore.entity.OrderDetail;
import com.example.bookstore.entity.User;
import com.example.bookstore.entity.Voucher;
import com.example.bookstore.exception.BadRequestException;
import com.example.bookstore.repository.AddressRepository;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.CartRepository;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private CartRepository cartRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AddressRepository addressRepository;
    @Mock
    private BookRepository bookRepository;
    @Mock
    private VoucherService voucherService;

    @InjectMocks
    private OrderService orderService;

    @Test
    void getOrderByIdForCustomerReturnsOrder() {
        Long userId = 1L;
        Long orderId = 10L;

        Address address = Address.builder().addressId(2L).build();
        Book book = Book.builder()
                .bookId(3L)
                .title("Clean Code")
                .coverImage("cover.png")
                .price(new BigDecimal("100.00"))
                .build();
        OrderDetail detail = OrderDetail.builder()
                .book(book)
                .quantity(2)
                .unitPrice(new BigDecimal("100.00"))
                .subtotal(new BigDecimal("200.00"))
                .build();

        Order order = Order.builder()
                .orderId(orderId)
                .address(address)
                .status("PENDING")
                .totalAmount(new BigDecimal("200.00"))
                .discountAmount(BigDecimal.ZERO)
                .shippingFee(BigDecimal.ZERO)
                .build();
        order.setOrderDetails(List.of(detail));

        when(orderRepository.findByOrderIdAndUserUserId(orderId, userId)).thenReturn(Optional.of(order));

        OrderResponse response = orderService.getOrderById(orderId, userId, false);

        assertEquals(orderId, response.getOrderId());
        assertEquals(1, response.getOrderDetails().size());
        assertEquals("Clean Code", response.getOrderDetails().get(0).getTitle());
    }

    @Test
    void getOrderByIdUsesDiscountedPriceForSubtotal() {
        Long userId = 1L;
        Long orderId = 20L;

        Address address = Address.builder().addressId(5L).build();
        Book book = Book.builder()
                .bookId(7L)
                .title("Effective Java")
                .price(new BigDecimal("100.00"))
                .discountPercent(20)
                .build();
        OrderDetail detail = OrderDetail.builder()
                .book(book)
                .quantity(3)
                .unitPrice(new BigDecimal("80.00"))
                .subtotal(new BigDecimal("240.00"))
                .build();

        Order order = Order.builder()
                .orderId(orderId)
                .address(address)
                .status("PENDING")
                .totalAmount(new BigDecimal("240.00"))
                .discountAmount(BigDecimal.ZERO)
                .shippingFee(BigDecimal.ZERO)
                .build();
        order.setOrderDetails(List.of(detail));

        when(orderRepository.findByOrderIdAndUserUserId(orderId, userId)).thenReturn(Optional.of(order));

        OrderResponse response = orderService.getOrderById(orderId, userId, false);

        assertEquals(new BigDecimal("240.00"), response.getItemsTotal());
        assertEquals(new BigDecimal("80.00"), response.getOrderDetails().get(0).getUnitPrice());
    }

    @Test
    void createOrderAtomicallyDeductsStockAndClaimsVoucher() {
        User user = User.builder().userId(1L).username("alice").build();
        Address address = Address.builder().addressId(2L).user(user).build();
        Book book = Book.builder().bookId(5L).title("DDD").price(new BigDecimal("100.00")).stockQuantity(5).build();
        CartItem item = CartItem.builder().book(book).quantity(2).build();
        Cart cart = Cart.builder().cartId(1L).user(user).items(new ArrayList<>(List.of(item))).build();
        Voucher voucher = Voucher.builder()
                .voucherId(9L)
                .code("SAVE10")
                .discountType("FIXED")
                .discountValue(new BigDecimal("10.00"))
                .build();

        CreateOrderRequest request = new CreateOrderRequest();
        request.setAddressId(2L);
        request.setVoucherCode("SAVE10");
        request.setPaymentMethod("COD");
        request.setShippingFee(BigDecimal.ZERO);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(addressRepository.findByAddressIdAndUserUserId(2L, 1L)).thenReturn(Optional.of(address));
        when(cartRepository.findFirstByUserUserIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.of(cart));
        when(voucherService.validateVoucher("SAVE10", new BigDecimal("200.00"))).thenReturn(voucher);
        when(bookRepository.deductStock(5L, 2)).thenReturn(1);
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setOrderId(99L);
            return o;
        });

        OrderResponse response = orderService.createOrder(1L, request);

        assertEquals(99L, response.getOrderId());
        assertEquals("PENDING", response.getStatus());
        assertEquals(new BigDecimal("30000.00"), response.getShippingFee());
        assertEquals(new BigDecimal("30190.00"), response.getTotalAmount());
        verify(bookRepository).deductStock(5L, 2);
        verify(voucherService).claimVoucherUsage(9L);
    }

    @Test
    void createOrderFailsWhenAtomicStockDeductionReturnsZero() {
        User user = User.builder().userId(1L).username("alice").build();
        Address address = Address.builder().addressId(2L).user(user).build();
        Book book = Book.builder().bookId(5L).title("DDD").price(new BigDecimal("100.00")).stockQuantity(1).build();
        CartItem item = CartItem.builder().book(book).quantity(2).build();
        Cart cart = Cart.builder().cartId(1L).user(user).items(new ArrayList<>(List.of(item))).build();

        CreateOrderRequest request = new CreateOrderRequest();
        request.setAddressId(2L);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(addressRepository.findByAddressIdAndUserUserId(2L, 1L)).thenReturn(Optional.of(address));
        when(cartRepository.findFirstByUserUserIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.of(cart));
        when(bookRepository.deductStock(5L, 2)).thenReturn(0);

        assertThrows(BadRequestException.class, () -> orderService.createOrder(1L, request));
        verify(orderRepository, never()).save(any());
    }

    @Test
    void cancelPendingOrderRestoresStockAndReleasesVoucher() {
        Book book = Book.builder().bookId(5L).title("DDD").price(new BigDecimal("100.00")).build();
        Voucher voucher = Voucher.builder().voucherId(9L).code("SAVE10").build();
        OrderDetail detail = OrderDetail.builder().book(book).quantity(2).unitPrice(new BigDecimal("100.00")).subtotal(new BigDecimal("200.00")).build();
        Order order = Order.builder()
                .orderId(50L)
                .address(Address.builder().addressId(2L).build())
                .voucher(voucher)
                .status("PENDING")
                .orderDetails(List.of(detail))
                .build();

        when(orderRepository.lockOwnedOrder(50L, 1L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse response = orderService.cancelOrder(50L, 1L, false);

        assertEquals("CANCELLED", response.getStatus());
        verify(bookRepository).restoreStock(5L, 2);
        verify(voucherService).releaseVoucherUsage(9L);
    }

    @Test
    void updateOrderStatusEnforcesStateMachineAndAdjustsSoldAndStock() {
        User user = User.builder().userId(1L).username("alice").build();
        Address address = Address.builder().addressId(2L).build();
        Book book = Book.builder().bookId(5L).title("DDD").build();
        Voucher voucher = Voucher.builder().voucherId(9L).code("SAVE10").build();
        OrderDetail detail = OrderDetail.builder().book(book).quantity(3).build();
        Order order = Order.builder()
                .orderId(60L)
                .user(user)
                .address(address)
                .voucher(voucher)
                .status("PENDING")
                .orderDetails(List.of(detail))
                .build();

        when(orderRepository.lockByIdAndNotDeleted(60L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateOrderStatusRequest confirmReq = new UpdateOrderStatusRequest();
        confirmReq.setStatus("CONFIRMED");
        AdminOrderResponse confirmed = orderService.updateOrderStatus(60L, confirmReq);
        assertEquals("CONFIRMED", confirmed.getStatus());
        verify(bookRepository).incrementSold(5L, 3);

        // Disallow backward transition CONFIRMED -> PENDING
        UpdateOrderStatusRequest backToPending = new UpdateOrderStatusRequest();
        backToPending.setStatus("PENDING");
        assertThrows(BadRequestException.class, () -> orderService.updateOrderStatus(60L, backToPending));

        // Cancel CONFIRMED order restores stock, decrements sold, and releases voucher
        UpdateOrderStatusRequest cancelReq = new UpdateOrderStatusRequest();
        cancelReq.setStatus("CANCELLED");
        AdminOrderResponse cancelled = orderService.updateOrderStatus(60L, cancelReq);
        assertEquals("CANCELLED", cancelled.getStatus());
        verify(bookRepository).restoreStock(5L, 3);
        verify(bookRepository).decrementSold(5L, 3);
        verify(voucherService).releaseVoucherUsage(9L);

        // Disallow transitioning out of terminal CANCELLED state
        assertThrows(BadRequestException.class, () -> orderService.updateOrderStatus(60L, confirmReq));
    }

    @Test
    void createOrderWithExplicitItemsSupportsBuyNowWithEmptyCart() {
        User user = User.builder().userId(1L).username("alice").build();
        Address address = Address.builder().addressId(2L).user(user).build();
        Book book = Book.builder()
                .bookId(9L)
                .title("Nghệ Thuật Yêu")
                .price(new BigDecimal("100000.00"))
                .discountPercent(10)
                .stockQuantity(10)
                .build();

        CreateOrderRequest.OrderItemRequest itemReq = new CreateOrderRequest.OrderItemRequest();
        itemReq.setBookId(9L);
        itemReq.setQuantity(2);

        CreateOrderRequest request = new CreateOrderRequest();
        request.setAddressId(2L);
        request.setPaymentMethod("COD");
        request.setItems(List.of(itemReq));

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(addressRepository.findByAddressIdAndUserUserId(2L, 1L)).thenReturn(Optional.of(address));
        when(bookRepository.findByBookId(9L)).thenReturn(Optional.of(book));
        when(cartRepository.findFirstByUserUserIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.empty());
        when(bookRepository.deductStock(9L, 2)).thenReturn(1);
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setOrderId(101L);
            return o;
        });

        OrderResponse response = orderService.createOrder(1L, request);

        assertEquals(101L, response.getOrderId());
        assertEquals(1, response.getOrderDetails().size());
        assertEquals(new BigDecimal("180000.00"), response.getItemsTotal());
        assertEquals(new BigDecimal("30000.00"), response.getShippingFee());
        assertEquals(new BigDecimal("210000.00"), response.getTotalAmount());
        verify(bookRepository).deductStock(9L, 2);
    }

    @Test
    void createOrderWithExplicitItemsOnlyRemovesSelectedItemsFromCart() {
        User user = User.builder().userId(1L).username("alice").build();
        Address address = Address.builder().addressId(2L).user(user).build();
        Book selectedBook = Book.builder().bookId(5L).title("Clean Code").price(new BigDecimal("200000.00")).stockQuantity(5).build();
        Book remainingBook = Book.builder().bookId(6L).title("Dune").price(new BigDecimal("150000.00")).stockQuantity(5).build();

        CartItem selectedCartItem = CartItem.builder().book(selectedBook).quantity(1).build();
        CartItem remainingCartItem = CartItem.builder().book(remainingBook).quantity(2).build();
        Cart cart = Cart.builder()
                .cartId(1L)
                .user(user)
                .items(new ArrayList<>(List.of(selectedCartItem, remainingCartItem)))
                .build();

        CreateOrderRequest.OrderItemRequest itemReq = new CreateOrderRequest.OrderItemRequest();
        itemReq.setBookId(5L);
        itemReq.setQuantity(1);

        CreateOrderRequest request = new CreateOrderRequest();
        request.setAddressId(2L);
        request.setPaymentMethod("COD");
        request.setItems(List.of(itemReq));

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(addressRepository.findByAddressIdAndUserUserId(2L, 1L)).thenReturn(Optional.of(address));
        when(bookRepository.findByBookId(5L)).thenReturn(Optional.of(selectedBook));
        when(cartRepository.findFirstByUserUserIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.of(cart));
        when(bookRepository.deductStock(5L, 1)).thenReturn(1);
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setOrderId(102L);
            return o;
        });

        OrderResponse response = orderService.createOrder(1L, request);

        assertEquals(102L, response.getOrderId());
        assertEquals(1, response.getOrderDetails().size());
        assertEquals(5L, response.getOrderDetails().get(0).getBookId());
        assertEquals(1, cart.getItems().size());
        assertEquals(6L, cart.getItems().get(0).getBook().getBookId());
        verify(bookRepository).deductStock(5L, 1);
        verify(bookRepository, never()).deductStock(6L, 2);
    }
}
