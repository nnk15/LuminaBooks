import apiClient from "./apiClient";

import { apiOrigin } from "../lib/utils";

export interface BannerPayload {
  title?: string;
  link?: string;
  status?: string;
  image?: string;
  imageUrl?: string;
}

export function resolveBannerImageUrl(
  imageValue?: string | null,
  bannerId?: string | number,
) {
  if (!imageValue) {
    return "";
  }

  const value = String(imageValue).trim();
  if (!value) {
    return "";
  }

  if (value.startsWith("data:image/") || /^https?:\/\//i.test(value)) {
    return value;
  }

  const normalized = value.replace(/^\/+/, "");

  if (normalized.startsWith("uploads/")) {
    return `${apiOrigin}/${normalized}`;
  }

  if (normalized.startsWith("upload/")) {
    return `${apiOrigin}/uploads/${normalized.slice("upload/".length)}`;
  }

  if (normalized.includes("/")) {
    return `${apiOrigin}/uploads/${normalized}`;
  }

  return `${apiOrigin}/uploads/banners/${normalized}`;
}

export async function getBanners(page = 0, size = 10, search = "") {
  return apiClient.get("/banners", {
    params: {
      page,
      size,
      search: search || undefined,
    },
  });
}

export async function createBanner(payload: BannerPayload) {
  return apiClient.post("/banners", payload);
}

export async function updateBanner(
  id: string | number,
  payload: BannerPayload,
) {
  return apiClient.put(`/banners/${id}`, payload);
}

export async function updateBannerStatus(id: string | number, status: string) {
  return apiClient.put(`/banners/${id}/status`, { status });
}

export async function uploadBannerImage(
  file: File,
  bannerId?: string | number,
) {
  const formData = new FormData();
  formData.append("file", file);

  if (bannerId !== undefined && bannerId !== null && String(bannerId).length) {
    formData.append("bannerId", String(bannerId));
  }

  return apiClient.post("/banners/upload", formData, {
    headers: {
      "Content-Type": "multipart/form-data",
    },
  });
}

export async function deleteBanner(id: string | number) {
  return apiClient.delete(`/banners/${id}`);
}
