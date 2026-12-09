package com.example.bookstore.service;

import com.example.bookstore.config.VnpayProperties;
import com.example.bookstore.dto.CreatePaymentUrlRequest;
import com.example.bookstore.dto.PaymentUrlResponse;
import com.example.bookstore.dto.VnpayReturnResponse;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.Order;
import com.example.bookstore.entity.OrderDetail;
import com.example.bookstore.entity.Payment;
import com.example.bookstore.exception.PaymentInvalidException;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.repository.PaymentRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@ApplicationScoped
public class PaymentService {

    private static final Logger LOG = Logger.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final BookRepository bookRepository;
    private final VoucherService voucherService;
    private final VnpayProperties vnpayProperties;

    public PaymentService(PaymentRepository paymentRepository,
                          OrderRepository orderRepository,
                          BookRepository bookRepository,
                          VoucherService voucherService,
                          VnpayProperties vnpayProperties) {
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.bookRepository = bookRepository;
        this.voucherService = voucherService;
        this.vnpayProperties = vnpayProperties;
    }

    @Transactional
    public PaymentUrlResponse createPaymentUrl(Long userId, CreatePaymentUrlRequest request, String clientIp) {
        if ("disabled".equals(vnpayProperties.tmnCode()) || "disabled".equals(vnpayProperties.hashSecret())) {
            throw new PaymentInvalidException("VNPay is unavailable");
        }
        Order order = orderRepository.lockOwnedOrder(request.getOrderId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (!"PENDING".equalsIgnoreCase(order.getStatus())) {
            throw new PaymentInvalidException("Order is not pending for payment");
        }
        if ("COD".equalsIgnoreCase(order.getPaymentMethod())) {
            throw new PaymentInvalidException("VNPay payment is not allowed for COD orders");
        }

        var existingPayment = paymentRepository.findByOrderOrderId(order.getOrderId());
        if (existingPayment.isPresent() && !"PENDING".equals(existingPayment.orElseThrow().getStatus())) {
            throw new PaymentInvalidException("Order already has a processed payment");
        }
        String txnRef = existingPayment.map(Payment::getTransactionCode)
                .orElseGet(() -> "txn-" + java.util.UUID.randomUUID());
        String createDate = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String amountInMinorUnit = order.getTotalAmount().multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).toPlainString();

        Map<String, String> params = new LinkedHashMap<>();
        params.put("vnp_Version", vnpayProperties.version());
        params.put("vnp_Command", vnpayProperties.command());
        params.put("vnp_TmnCode", vnpayProperties.tmnCode());
        params.put("vnp_Amount", amountInMinorUnit);
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", txnRef);
        params.put("vnp_OrderInfo", "Order " + order.getOrderId());
        params.put("vnp_OrderType", vnpayProperties.orderType());
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", vnpayProperties.returnUrl());
        params.put("vnp_IpAddr", clientIp);
        params.put("vnp_CreateDate", createDate);
        params.put("vnp_ExpireDate", LocalDateTime.now().plusMinutes(15).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));

        String paymentUrl = buildPaymentUrl(params);

        Payment payment = Payment.builder()
                .order(order)
                .amount(order.getTotalAmount())
                .method("VNPAY")
                .transactionCode(txnRef)
                .status("PENDING")
                .paidAt(null)
                .build();
        if (existingPayment.isEmpty()) {
            paymentRepository.save(payment);
        }

        return PaymentUrlResponse.builder().paymentUrl(paymentUrl).build();
    }

    @Transactional
    public VnpayReturnResponse handleVnpayReturn(Map<String, String> params) {
        return processVnpayReturn(params);
    }

    private VnpayReturnResponse processVnpayReturn(Map<String, String> params) {
        String secureHash = params.get("vnp_SecureHash");
        if (secureHash == null || secureHash.isBlank()) {
            throw new PaymentInvalidException("Missing VNPay secure hash");
        }

        if (!isValidSignature(params)) {
            LOG.warnf("Rejected VNPay return with invalid signature for txnRef=%s", params.get("vnp_TxnRef"));
            throw new PaymentInvalidException("Invalid VNPay signature");
        }

        String transactionCode = params.get("vnp_TxnRef");
        Payment payment = paymentRepository.lockByTransactionCode(transactionCode)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));

        String responseCode = params.get("vnp_ResponseCode");
        String transactionStatus = params.get("vnp_TransactionStatus");
        boolean success = "00".equals(responseCode) && "00".equals(transactionStatus);

        if (!hasValidAmount(payment, params.get("vnp_Amount"))) {
            LOG.warnf("Rejected VNPay return with invalid amount=%s for txnRef=%s", params.get("vnp_Amount"), transactionCode);
            throw new PaymentInvalidException("Invalid VNPay amount");
        }

        Order order = orderRepository.lockByIdAndNotDeleted(payment.getOrder().getOrderId())
                .orElse(payment.getOrder());
        if ("PENDING".equalsIgnoreCase(payment.getStatus()) && "PENDING".equalsIgnoreCase(order.getStatus())) {
            completePayment(payment, order, success);
        }

        return VnpayReturnResponse.builder()
                .responseCode(responseCode)
                .message(success ? "Payment successful" : "Payment failed")
                .orderId(order.getOrderId())
                .paymentStatus(payment.getStatus())
                .orderStatus(order.getStatus())
                .build();
    }

    private Map<Long, Integer> aggregateOrderQuantities(Order order) {
        Map<Long, Integer> quantities = new TreeMap<>();
        if (order.getOrderDetails() == null) {
            return quantities;
        }
        for (OrderDetail orderDetail : order.getOrderDetails()) {
            if (orderDetail == null || orderDetail.getBook() == null || orderDetail.getBook().getBookId() == null) {
                continue;
            }
            int quantity = orderDetail.getQuantity() == null ? 0 : orderDetail.getQuantity();
            if (quantity > 0) {
                quantities.merge(orderDetail.getBook().getBookId(), quantity, Integer::sum);
            }
        }
        return quantities;
    }

    private void updateBookSalesStats(Order order) {
        for (Map.Entry<Long, Integer> entry : aggregateOrderQuantities(order).entrySet()) {
            bookRepository.incrementSold(entry.getKey(), entry.getValue());
        }
    }

    private void restoreOrderStock(Order order) {
        for (Map.Entry<Long, Integer> entry : aggregateOrderQuantities(order).entrySet()) {
            bookRepository.restoreStock(entry.getKey(), entry.getValue());
        }
    }

    private boolean isValidSignature(Map<String, String> params) {
        String secureHash = params.get("vnp_SecureHash");
        String secureHashType = params.get("vnp_SecureHashType");
        if ("disabled".equals(vnpayProperties.hashSecret())
                || !vnpayProperties.tmnCode().equals(params.get("vnp_TmnCode"))) {
            return false;
        }
        if (secureHash == null || secureHash.isBlank()) {
            return false;
        }
        if (secureHashType != null && !secureHashType.isBlank() && !"HmacSHA512".equalsIgnoreCase(secureHashType)) {
            return false;
        }
        Map<String, String> sortedParams = new LinkedHashMap<>();
        params.entrySet().stream()
                .filter(entry -> !"vnp_SecureHash".equals(entry.getKey()) && !"vnp_SecureHashType".equals(entry.getKey()))
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> sortedParams.put(entry.getKey(), entry.getValue()));

        // Build canonical UTF-8 URL-encoded string matching buildPaymentUrl & VNPay 2.1.0 spec
        StringBuilder dataToHash = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, String> entry : sortedParams.entrySet()) {
            if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                if (!first) {
                    dataToHash.append('&');
                }
                dataToHash.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
                first = false;
            }
        }

        String expectedHash = hmacSha512(dataToHash.toString());
        return constantTimeHexEquals(expectedHash, secureHash);
    }

    private boolean constantTimeHexEquals(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        byte[] expectedBytes = expected.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = actual.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expectedBytes, actualBytes);
    }

    private String buildPaymentUrl(Map<String, String> params) {
        String queryString = params.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));

        String secureHash = hmacSha512(queryString);
        return vnpayProperties.payUrl() + "?" + queryString + "&vnp_SecureHash=" + secureHash;
    }

    private String hmacSha512(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            SecretKeySpec secretKeySpec = new SecretKeySpec(vnpayProperties.hashSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA512");
            mac.init(secretKeySpec);
            byte[] hashBytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hashBytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new PaymentInvalidException("Unable to generate VNPay signature");
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @Transactional
    public java.util.Map<String, String> handleVnpayIpn(java.util.Map<String, String> params) {
        return processVnpayIpn(params);
    }

    private java.util.Map<String, String> processVnpayIpn(java.util.Map<String, String> params) {
        java.util.Map<String, String> resp = new java.util.HashMap<>();

        // 1. Validate signature
        if (!isValidSignature(params)) {
            LOG.warnf("Rejected VNPay IPN with invalid signature for txnRef=%s", params.get("vnp_TxnRef"));
            resp.put("RspCode", "97");
            resp.put("Message", "Invalid signature");
            return resp;
        }

        // 2. Get txnRef and responseCode
        String transactionCode = params.get("vnp_TxnRef");
        String responseCode = params.get("vnp_ResponseCode");

        // 3. Find payment by transaction code -> then get order
        java.util.Optional<Payment> paymentOpt = paymentRepository.lockByTransactionCode(transactionCode);
        if (paymentOpt.isEmpty()) {
            resp.put("RspCode", "01");
            resp.put("Message", "Order not found");
            return resp;
        }

        Payment payment = paymentOpt.get();
        Order order = orderRepository.lockByIdAndNotDeleted(payment.getOrder().getOrderId())
                .orElse(payment.getOrder());

        if (!hasValidAmount(payment, params.get("vnp_Amount"))) {
            return Map.of("RspCode", "04", "Message", "Invalid amount");
        }
        if (!"PENDING".equalsIgnoreCase(payment.getStatus()) || !"PENDING".equalsIgnoreCase(order.getStatus())) {
            return Map.of("RspCode", "02", "Message", "Order already confirmed");
        }

        boolean success = "00".equals(responseCode) && "00".equals(params.get("vnp_TransactionStatus"));
        completePayment(payment, order, success);
        return Map.of("RspCode", "00", "Message", "Confirm Success");
    }

    private boolean hasValidAmount(Payment payment, String amount) {
        return amount != null && amount.matches("[0-9]{1,20}")
                && payment.getAmount().movePointRight(2).setScale(0, RoundingMode.HALF_UP)
                .compareTo(new BigDecimal(amount)) == 0;
    }

    private void completePayment(Payment payment, Order order, boolean success) {
        LocalDateTime now = LocalDateTime.now();
        payment.setStatus(success ? "PAID" : "FAILED");
        payment.setPaidAt(success ? now : null);
        paymentRepository.save(payment);
        order.setStatus(success ? "CONFIRMED" : "CANCELLED");
        order.setUpdatedAt(now);
        orderRepository.save(order);
        if (success) {
            updateBookSalesStats(order);
            LOG.infof("VNPay payment confirmed: orderId=%d txnRef=%s", order.getOrderId(), payment.getTransactionCode());
        } else {
            restoreOrderStock(order);
            if (order.getVoucher() != null && order.getVoucher().getVoucherId() != null) {
                voucherService.releaseVoucherUsage(order.getVoucher().getVoucherId());
            }
            LOG.infof("VNPay payment failed and order cancelled: orderId=%d txnRef=%s", order.getOrderId(), payment.getTransactionCode());
        }
    }
}
