package com.example.bookstore.controller;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import org.jboss.resteasy.reactive.RestResponse;
import com.example.bookstore.dto.RevenueByDayResponse;
import com.example.bookstore.dto.RevenueByMonthResponse;
import com.example.bookstore.dto.StatsSummaryResponse;
import com.example.bookstore.service.StatService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Path("/api/stats")
@RolesAllowed("ADMIN")
public class StatController {

    private final StatService statService;

    public StatController(StatService statService) {
        this.statService = statService;
    }

    @GET
    @Path("/summary")
    public RestResponse<StatsSummaryResponse> getSummary() {
        return RestResponse.ok(statService.getSummary());
    }

    @GET
    @Path("/revenue-by-month")
    public RestResponse<List<RevenueByMonthResponse>> getRevenueByMonth() {
        return RestResponse.ok(statService.getRevenueByMonth());
    }

    @GET
    @Path("/revenue")
    public RestResponse<BigDecimal> getRevenueByDateRange(
            @QueryParam("startDate") LocalDate startDate,
            @QueryParam("endDate") LocalDate endDate) {
        return RestResponse.ok(statService.getRevenueByDateRange(startDate, endDate));
    }

    @GET
    @Path("/revenue/last-7-days")
    public RestResponse<List<RevenueByDayResponse>> getRevenueLast7Days() {
        return RestResponse.ok(statService.getRevenueLast7Days());
    }
}
