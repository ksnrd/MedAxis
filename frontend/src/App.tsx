import { Navigate, Route, Routes } from "react-router-dom";
import ProtectedRoute from "./components/ProtectedRoute";
import AppLayout from "./components/AppLayout";
import LoginPage from "./pages/LoginPage";
import HomePage from "./pages/HomePage";
import PlaceholderPage from "./pages/PlaceholderPage";

export default function App() {
  return <Routes>
    <Route path="/login" element={<LoginPage />} />
    <Route element={<ProtectedRoute />}>
      <Route element={<AppLayout />}>
        <Route index element={<HomePage />} />
        <Route path="dashboard" element={<PlaceholderPage title="Dashboard" />} />
        <Route path="registration" element={<PlaceholderPage title="Patient Registration" />} />
        <Route path="patients" element={<PlaceholderPage title="Patient Search" />} />
        <Route path="appointments" element={<PlaceholderPage title="Appointment Management" />} />
        <Route path="doctor-workbench" element={<PlaceholderPage title="Doctor Workbench" />} />
        <Route path="op-billing" element={<PlaceholderPage title="OP Billing" />} />
        <Route path="pharmacy" element={<PlaceholderPage title="Pharmacy" />} />
        <Route path="admin" element={<PlaceholderPage title="Admin Masters" />} />
      </Route>
    </Route>
    <Route path="*" element={<Navigate to="/" replace />} />
  </Routes>;
}