// One small helper for every call to the Spring Boot backend.
const API_URL = import.meta.env.VITE_API_URL || "http://localhost:8080";

const TOKEN_KEY = "stagepass_token";

export function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function saveToken(token) {
  localStorage.setItem(TOKEN_KEY, token);
}

export function clearToken() {
  localStorage.removeItem(TOKEN_KEY);
}

// Sends a request and returns the JSON body. Throws an Error with the backend's message on failure.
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
    throw new Error("Could not reach the server. Is the backend running?");
  }

  if (response.status === 204) return null;

  const data = await response.json().catch(() => null);
  if (!response.ok) {
    const details = data?.details?.length ? " " + data.details.join(", ") : "";
    const error = new Error((data?.message || "Request failed") + details);
    error.status = response.status;
    throw error;
  }
  return data;
}

export function formatMoney(amount) {
  return "₹" + Number(amount).toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

export function formatDateTime(value) {
  return new Date(value).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" });
}
