import { clsx, type ClassValue } from "clsx";
import { twMerge } from "tailwind-merge";

export const apiOrigin = (import.meta.env.VITE_API_BASE_URL ?? "")
  .replace(/\/api\/?$/, "")
  .replace(/\/$/, "");

export const BOOK_PLACEHOLDER_IMAGE =
  "data:image/svg+xml;charset=UTF-8," +
  encodeURIComponent(
    '<svg xmlns="http://www.w3.org/2000/svg" width="320" height="440" viewBox="0 0 320 440">' +
      '<rect width="320" height="440" fill="#f3efe6"/>' +
      '<rect x="24" y="24" width="272" height="392" rx="16" fill="#e8dfd1" stroke="#cbbba4" stroke-width="2"/>' +
      '<path d="M115 160h90v110h-90z" fill="none" stroke="#8a7459" stroke-width="4" stroke-linejoin="round"/>' +
      '<path d="M160 160v110" stroke="#8a7459" stroke-width="3"/>' +
      '<text x="160" y="310" text-anchor="middle" fill="#6f5d47" font-family="sans-serif" font-size="16" font-weight="600">LuminaBooks</text>' +
      "</svg>",
  );

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

export function resolveAssetUrl(
  path?: string,
  fallback = BOOK_PLACEHOLDER_IMAGE,
) {
  if (!path) {
    return fallback;
  }

  const trimmed = String(path).trim();
  if (!trimmed) {
    return fallback;
  }

  if (
    /^(https?:)?\/\//i.test(trimmed) ||
    trimmed.startsWith("data:") ||
    trimmed.startsWith("blob:")
  ) {
    return trimmed;
  }

  if (trimmed.startsWith("/uploads/")) {
    return `${apiOrigin}${trimmed}`;
  }

  if (trimmed.startsWith("/")) {
    return trimmed;
  }

  if (trimmed.startsWith("uploads/")) {
    return `${apiOrigin}/${trimmed}`;
  }

  return `${apiOrigin}/uploads/${trimmed}`;
}
