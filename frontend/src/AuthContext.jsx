import { createContext, useContext, useState } from "react";
import { api, clearToken, saveToken } from "./api.js";

const AuthContext = createContext(null);
const USER_KEY = "stagepass_user";

// Keeps the logged-in user (name, email, role) available to every page.
export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    const stored = localStorage.getItem(USER_KEY);
    return stored ? JSON.parse(stored) : null;
  });

  async function login(email, password) {
    const data = await api("/api/auth/login", { method: "POST", body: { email, password } });
    saveToken(data.token);
    localStorage.setItem(USER_KEY, JSON.stringify(data.user));
    setUser(data.user);
    return data.user;
  }

  async function register(name, email, password) {
    await api("/api/auth/register", { method: "POST", body: { name, email, password } });
    return login(email, password);
  }

  function logout() {
    clearToken();
    localStorage.removeItem(USER_KEY);
    setUser(null);
  }

  return <AuthContext.Provider value={{ user, login, register, logout }}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  return useContext(AuthContext);
}
