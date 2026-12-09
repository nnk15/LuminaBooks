import apiClient from "./apiClient";
import type { User, Order } from "../types";

export interface UpdateUserProfilePayload {
  fullName?: string;
  email?: string;
  phone?: string;
  addresses?: UserAddress[];
}

export interface UserAddress {
  addressId?: number | string;
  receiverName?: string;
  phone?: string;
  province?: string;
  district?: string;
  ward?: string;
  detailAddress?: string;
  isDefault?: boolean;
}

export interface CreateUserAddressPayload {
  receiverName: string;
  phone: string;
  province: string;
  district: string;
  ward: string;
  detailAddress: string;
  isDefault?: boolean;
}

async function requestWithFallback<T>(
  method: "get" | "put",
  payload?: UpdateUserProfilePayload,
) {
  const endpoints = ["/users/profile", "/users/me"];
  let lastError: unknown;

  for (const endpoint of endpoints) {
    try {
      if (method === "get") {
        return await apiClient.get<T>(endpoint);
      }

      return await apiClient.put<T>(endpoint, payload);
    } catch (error: any) {
      const status = error?.response?.status;
      if (status !== 404 && status !== 405) {
        throw error;
      }
      lastError = error;
    }
  }

  throw lastError;
}

export function getUserProfile() {
  return requestWithFallback<User>("get");
}

export function updateUserProfile(payload: UpdateUserProfilePayload) {
  return requestWithFallback<User>("put", payload);
}

export function getUserAddresses() {
  return apiClient.get<UserAddress[]>("/addresses");
}

export function createUserAddress(payload: CreateUserAddressPayload) {
  return apiClient.post<UserAddress>("/addresses", payload);
}

export async function setDefaultUserAddress(addressId: number | string) {
  const id = encodeURIComponent(String(addressId));
  const endpoints = [
    `/addresses/${id}/default`,
    `/addresses/${id}`,
    `/users/profile/default-address`,
    `/users/default-address`,
  ];

  let lastError: unknown;

  for (const endpoint of endpoints) {
    try {
      return await apiClient.put(endpoint, { addressId, isDefault: true });
    } catch (error: any) {
      const status = error?.response?.status;
      if (status !== 404 && status !== 405) {
        throw error;
      }
      lastError = error;
    }
  }

  throw lastError ?? new Error("Không thể thiết lập địa chỉ mặc định.");
}

export function getMyOrders() {
  return apiClient.get<Order[]>("/orders/my");
}

export function getOrderDetail(orderId: string | number) {
  return apiClient.get<Order>(
    `/orders/${encodeURIComponent(String(orderId))}`,
  );
}
