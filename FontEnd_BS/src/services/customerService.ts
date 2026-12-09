import apiClient from "./apiClient";

export async function getUsers(page = 0, size = 10, search = "") {
  return apiClient.get("/users", {
    params: { page, size, keyword: search },
  });
}

export async function toggleUserStatus(id: string | number, status: string) {
  return apiClient.put(`/users/${id}/status`, { status });
}
