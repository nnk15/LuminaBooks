package com.example.bookstore.controller;

import com.example.bookstore.dto.RevenueByMonthResponse;
import com.example.bookstore.dto.StatsSummaryResponse;
import com.example.bookstore.service.StatService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StatControllerTest {
    private final StatService statService = mock(StatService.class);
    private final StatController controller = new StatController(statService);

    @Test
    void summaryEndpointReturnsDashboardStats() throws Exception {
        StatsSummaryResponse response = StatsSummaryResponse.builder()
                .totalRevenue(new BigDecimal("1250000.50"))
                .totalOrders(245L)
                .totalCustomers(180L)
                .build();
        when(statService.getSummary()).thenReturn(response);

        var result = controller.getSummary();
        assertEquals(200, result.getStatus());
        assertEquals(response, result.getEntity());
    }

    @Test
    void revenueByMonthEndpointReturnsMonthlyRevenueList() throws Exception {
        when(statService.getRevenueByMonth()).thenReturn(List.of(
                RevenueByMonthResponse.builder()
                        .month(1)
                        .monthName("January")
                        .revenue(new BigDecimal("1200.00"))
                        .build()
        ));

        var result = controller.getRevenueByMonth();
        assertEquals(200, result.getStatus());
        assertEquals(new BigDecimal("1200.00"), result.getEntity().getFirst().getRevenue());
    }

    @Test
    void revenueByDateRangeEndpointReturnsFilteredRevenue() throws Exception {
        LocalDate startDate = LocalDate.of(2026, 8, 1);
        LocalDate endDate = LocalDate.of(2026, 8, 31);
        when(statService.getRevenueByDateRange(startDate, endDate)).thenReturn(new BigDecimal("250000.00"));

        var result = controller.getRevenueByDateRange(startDate, endDate);
        assertEquals(200, result.getStatus());
        assertEquals(new BigDecimal("250000.00"), result.getEntity());
    }
}
