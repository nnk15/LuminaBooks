import axios, { AxiosError, type AxiosRequestHeaders } from "axios";
import { clearAuthSession, getAuthToken } from "../lib/authStorage";
import { apiOrigin } from "../lib/utils";

const baseURL = `${apiOrigin}/api`;
const configuredTimeout = Number(import.meta.env.VITE_API_TIMEOUT_MS);
const timeout =
  Number.isFinite(configuredTimeout) && configuredTimeout > 0
    ? configuredTimeout
    : 15000;

const apiClient = axios.create({
  baseURL,
  timeout,
  headers: {
    "Content-Type": "application/json",
  },
});

apiClient.interceptors.request.use(
  (config) => {
    if (typeof config.url === "string") {
      if (config.url === "/api") {
        config.url = "/";
      } else if (config.url.startsWith("/api/")) {
        config.url = config.url.slice(4);
      } else if (config.url.startsWith("api/")) {
        config.url = `/${config.url.slice(4)}`;
      }
    }

    const token = getAuthToken();
    if (token) {
      if (config.headers) {
        (config.headers as Record<string, string>).Authorization =
          `Bearer ${token}`;
      } else {
        config.headers = {
          Authorization: `Bearer ${token}`,
        } as AxiosRequestHeaders;
      }
    }
    return config;
  },
  (error) => Promise.reject(error),
);

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    const requestUrl = error.config?.url ?? "";
    const isLoginRequest =
      requestUrl === "/auth/login" ||
      requestUrl === "/api/auth/login" ||
      requestUrl.endsWith("/auth/login");

    if (error.response?.status === 401 && !isLoginRequest) {
      clearAuthSession();
      if (
        typeof window !== "undefined" &&
        window.location.pathname !== "/login"
      ) {
        window.location.assign("/login");
      }
    }
    return Promise.reject(error);
  },
);

export default apiClient;
