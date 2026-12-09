package com.example.bookstore.service;

import com.example.bookstore.dto.RevenueByMonthResponse;
import com.example.bookstore.dto.StatsSummaryResponse;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private StatService statService;

    @Test
    void getSummaryUsesAggregatedDatabaseQueries() {
        when(orderRepository.sumTotalRevenue()).thenReturn(new BigDecimal("1250000"));
        when(orderRepository.countActiveOrders()).thenReturn(15L);
        when(userRepository.countCustomers()).thenReturn(8L);

        StatsSummaryResponse summary = statService.getSummary();

        assertEquals(new BigDecimal("1250000"), summary.getTotalRevenue());
        assertEquals(15L, summary.getTotalOrders());
        assertEquals(8L, summary.getTotalCustomers());
    }

    @Test
    void getRevenueByMonthUsesSingleGroupedQueryForAll12Months() {
        int currentYear = LocalDate.now().getYear();
        when(orderRepository.findMonthlyRevenueByYear(currentYear)).thenReturn(List.of(
                new Object[]{1, new BigDecimal("500000")},
                new Object[]{6, new BigDecimal("750000")}
        ));

        List<RevenueByMonthResponse> months = statService.getRevenueByMonth();

        assertEquals(12, months.size());
        assertEquals(new BigDecimal("500000"), months.get(0).getRevenue());
        assertEquals(BigDecimal.ZERO, months.get(1).getRevenue());
        assertEquals(new BigDecimal("750000"), months.get(5).getRevenue());
        verify(orderRepository).findMonthlyRevenueByYear(currentYear);
    }
}
