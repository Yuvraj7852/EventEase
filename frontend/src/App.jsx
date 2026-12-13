import { Navigate, Route, Routes, useLocation } from "react-router-dom";
import { useAuth } from "./AuthContext.jsx";
import Navbar from "./components/Navbar.jsx";
import EventsPage from "./pages/EventsPage.jsx";
import EventDetailPage from "./pages/EventDetailPage.jsx";
import CheckoutPage from "./pages/CheckoutPage.jsx";
import LoginPage from "./pages/LoginPage.jsx";
import RegisterPage from "./pages/RegisterPage.jsx";
import MyBookingsPage from "./pages/MyBookingsPage.jsx";
import PaymentHistoryPage from "./pages/PaymentHistoryPage.jsx";
import PaymentPage from "./pages/PaymentPage.jsx";
import TicketPage from "./pages/TicketPage.jsx";
import AdminPage from "./pages/AdminPage.jsx";
import AdminPaymentsPage from "./pages/AdminPaymentsPage.jsx";
import AdminScanPage from "./pages/AdminScanPage.jsx";
import VerifyTicketPage from "./pages/VerifyTicketPage.jsx";

function Protected({ roles, children }) {
  const { user } = useAuth();
  const location = useLocation();
  if (!user) return <Navigate to="/login" replace state={{ from: location }} />;
  if (roles && !roles.includes(user.role)) return <Navigate to="/" replace />;
  return children;
}

export default function App() {
  return (
    <div className="min-h-screen flex flex-col">
      <Navbar />
      <main className="mx-auto w-full max-w-6xl flex-1 px-4 pt-6 pb-16 print:max-w-none print:p-0">
        <Routes>
          <Route path="/" element={<EventsPage />} />
          <Route path="/events/:eventId" element={<EventDetailPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/checkout/:eventId" element={<Protected><CheckoutPage /></Protected>} />
          <Route path="/bookings" element={<Protected><MyBookingsPage /></Protected>} />
          <Route path="/payments" element={<Protected><PaymentHistoryPage /></Protected>} />
          <Route path="/pay/:bookingId" element={<Protected><PaymentPage /></Protected>} />
          <Route path="/ticket/:bookingId" element={<Protected><TicketPage /></Protected>} />
          <Route path="/admin" element={<Protected roles={["ADMIN"]}><AdminPage /></Protected>} />
          <Route path="/admin/payments" element={<Protected roles={["ADMIN"]}><AdminPaymentsPage /></Protected>} />
          <Route path="/admin/scan" element={<Protected roles={["ADMIN", "STAFF"]}><AdminScanPage /></Protected>} />
          <Route path="/verify/:code" element={<Protected roles={["ADMIN", "STAFF"]}><VerifyTicketPage /></Protected>} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
    </div>
  );
}
