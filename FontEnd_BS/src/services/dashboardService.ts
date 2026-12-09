import apiClient from "./apiClient";

export async function getStatsSummary() {
  return apiClient.get("/stats/summary");
}

export async function getRevenueLast7Days() {
  return apiClient.get("/stats/revenue/last-7-days");
}

export async function getRevenueByDateRange(
  startDate?: string,
  endDate?: string,
) {
  return apiClient.get("/stats/revenue", {
    params: {
      ...(startDate ? { startDate } : {}),
      ...(endDate ? { endDate } : {}),
    },
  });
}
