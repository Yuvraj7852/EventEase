// Centralized API helper for communicating with the EventEase Spring Boot backend.
const API_URL = import.meta.env.VITE_API_URL || "http://localhost:8080";

const TOKEN_KEY = "stagepass_token";
const USER_KEY = "stagepass_user";

export function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function saveToken(token) {
  localStorage.setItem(TOKEN_KEY, token);
}

export function clearToken() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

// Sends a request and returns parsed JSON. Handles expired JWT (401) cleanly.
export async function api(path, { method = "GET", body, headers = {} } = {}) {
  const token = getToken();
  const requestHeaders = { ...headers };
  if (body !== undefined) requestHeaders["Content-Type"] = "application/json";
  if (token) requestHeaders["Authorization"] = "Bearer " + token;

  let response;
  try {
    response = await fetch(API_URL + path, {
      method,
      headers: requestHeaders,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new Error("Could not reach the server. Please verify the backend is running.");
  }

  if (response.status === 204) return null;

  const data = await response.json().catch(() => null);
  if (!response.ok) {
    if (response.status === 401 && token && !path.startsWith("/api/auth/")) {
      clearToken();
      window.dispatchEvent(new CustomEvent("auth:expired"));
    }
    const details = data?.details?.length ? " " + data.details.join(", ") : "";
    const error = new Error((data?.message || "Request failed") + details);
    error.status = response.status;
    error.data = data;
    throw error;
  }
  return data;
}

export function formatMoney(amount) {
  const num = Number(amount || 0);
  return "₹" + num.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

export function formatDateTime(value) {
  if (!value) return "—";
  return new Date(value).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" });
}

export function formatDateOnly(value) {
  if (!value) return "—";
  return new Date(value).toLocaleDateString("en-IN", { dateStyle: "medium" });
}
