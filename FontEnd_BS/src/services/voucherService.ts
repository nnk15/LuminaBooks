import apiClient from "./apiClient";

export interface VoucherPayload {
  code?: string;
  description?: string;
  discountType?: string;
  discountValue?: number;
  minOrderValue?: number;
  maxDiscountAmount?: number;
  usageLimit?: number;
  startDate?: string;
  endDate?: string;
  status?: string;
}

export async function getVouchers(page = 0, size = 10, search = "") {
  return apiClient.get("/vouchers/admin", {
    params: { page, size, keyword: search },
  });
}

export async function getPublicVouchers() {
  return apiClient.get("/vouchers");
}

export async function createVoucher(payload: VoucherPayload) {
  return apiClient.post("/vouchers", payload);
}

export async function updateVoucher(
  id: string | number,
  payload: VoucherPayload,
) {
  return apiClient.put(`/vouchers/${id}`, payload);
}

export async function deleteVoucher(id: string | number) {
  return apiClient.delete(`/vouchers/${id}`);
}
