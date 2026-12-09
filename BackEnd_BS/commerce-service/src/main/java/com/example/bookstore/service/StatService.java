package com.example.bookstore.service;

import com.example.bookstore.dto.RevenueByDayResponse;
import com.example.bookstore.dto.RevenueByMonthResponse;
import com.example.bookstore.dto.StatsSummaryResponse;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.repository.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class StatService {

    private static final String[] MONTH_NAMES = {
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
    };

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;

    public StatService(OrderRepository orderRepository, UserRepository userRepository) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public StatsSummaryResponse getSummary() {
        BigDecimal totalRevenue = orderRepository.sumTotalRevenue();
        long totalOrders = orderRepository.countActiveOrders();
        long totalCustomers = userRepository.countCustomers();

        return StatsSummaryResponse.builder()
                .totalRevenue(totalRevenue == null ? BigDecimal.ZERO : totalRevenue)
                .totalOrders(totalOrders)
                .totalCustomers(totalCustomers)
                .build();
    }

    @Transactional
    public List<RevenueByMonthResponse> getRevenueByMonth() {
        int currentYear = LocalDate.now().getYear();
        List<Object[]> rawResults = orderRepository.findMonthlyRevenueByYear(currentYear);
        Map<Integer, BigDecimal> revenueByMonth = new HashMap<>();

        for (Object[] row : rawResults) {
            if (row == null || row.length < 2 || row[0] == null) {
                continue;
            }
            int month = ((Number) row[0]).intValue();
            BigDecimal revenue = toBigDecimal(row[1]);
            revenueByMonth.put(month, revenue);
        }

        List<RevenueByMonthResponse> results = new ArrayList<>(12);
        for (int month = 1; month <= 12; month++) {
            results.add(RevenueByMonthResponse.builder()
                    .month(month)
                    .monthName(MONTH_NAMES[month - 1])
                    .revenue(revenueByMonth.getOrDefault(month, BigDecimal.ZERO))
                    .build());
        }

        return results;
    }

    @Transactional
    public BigDecimal getRevenueByDateRange(LocalDate startDate, LocalDate endDate) {
        LocalDate effectiveStart = startDate != null ? startDate : LocalDate.now().withDayOfMonth(1);
        LocalDate effectiveEnd = endDate != null ? endDate : LocalDate.now();

        if (effectiveStart.isAfter(effectiveEnd)) {
            LocalDate swap = effectiveStart;
            effectiveStart = effectiveEnd;
            effectiveEnd = swap;
        }

        LocalDateTime startDateTime = effectiveStart.atStartOfDay();
        LocalDateTime endDateTime = effectiveEnd.plusDays(1).atStartOfDay();

        BigDecimal revenue = orderRepository.sumPaidRevenueBetween(startDateTime, endDateTime);
        return revenue == null ? BigDecimal.ZERO : revenue;
    }

    @Transactional
    public List<RevenueByDayResponse> getRevenueLast7Days() {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(6);
        LocalDateTime startDateTime = startDate.atStartOfDay();

        List<Object[]> rawResults = orderRepository.findDailyRevenueSince(startDateTime);
        Map<LocalDate, BigDecimal> revenueByDate = new LinkedHashMap<>();
        for (Object[] row : rawResults) {
            LocalDate date;
            if (row[0] instanceof java.sql.Date sqlDate) {
                date = sqlDate.toLocalDate();
            } else if (row[0] instanceof LocalDate localDate) {
                date = localDate;
            } else {
                date = LocalDate.parse(row[0].toString());
            }
            revenueByDate.put(date, toBigDecimal(row[1]));
        }

        List<RevenueByDayResponse> results = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate date = startDate.plusDays(i);
            results.add(RevenueByDayResponse.builder()
                    .date(date.toString())
                    .revenue(revenueByDate.getOrDefault(date, BigDecimal.ZERO))
                    .build());
        }

        return results;
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        return new BigDecimal(value.toString());
    }
}
