import apiClient from "./apiClient";
import type { Book } from "../types";

export interface Banner {
  id: string;
  image?: string;
  imageUrl?: string;
  title?: string;
  subtitle?: string;
  link?: string;
  status?: string;
  isActive?: boolean;
  active?: boolean;
  ctaText?: string;
  ctaLink?: string;
}

export interface Category {
  id: string;
  name: string;
  description?: string;
  image?: string;
  imageUrl?: string;
}

export function getBanners() {
  return apiClient.get<Banner[]>("/banners");
}

export function getCategories() {
  return apiClient.get<Category[]>("/categories");
}

export function getFeaturedBooks(size = 8) {
  return apiClient.get<Book[]>("/books", {
    params: { size },
  });
}
