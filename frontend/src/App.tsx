import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { AuthProvider } from "./context/AuthContext";
import { Navbar } from "./components/Navbar";
import { ProtectedRoute } from "./components/ProtectedRoute";
import { RegisterPage } from "./pages/RegisterPage";
import { LoginPage } from "./pages/LoginPage";
import { DashboardPage } from "./pages/DashboardPage";
import { ElectionsPage } from "./pages/ElectionsPage";
import { ElectionDetailPage } from "./pages/ElectionDetailPage";
import { ResultsPage } from "./pages/ResultsPage";
import { AuditPage } from "./pages/AuditPage";
import { CreateElectionPage } from "./pages/CreateElectionPage";

function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <div className="page-shell">
          <Navbar />

          <Routes>
            <Route path="/" element={<Navigate to="/elections" replace />} />
            <Route path="/register" element={<RegisterPage />} />
            <Route path="/login" element={<LoginPage />} />
            <Route
              path="/dashboard"
              element={
                <ProtectedRoute>
                  <DashboardPage />
                </ProtectedRoute>
              }
            />
            <Route path="/elections" element={<ElectionsPage />} />
            <Route path="/elections/:id" element={<ElectionDetailPage />} />
            <Route path="/elections/:id/results" element={<ResultsPage />} />
            <Route path="/audit" element={<AuditPage />} />
            <Route
              path="/admin/elections/new"
              element={
                <ProtectedRoute roles={["ADMIN"]}>
                  <CreateElectionPage />
                </ProtectedRoute>
              }
            />
            <Route path="*" element={<Navigate to="/elections" replace />} />
          </Routes>
        </div>
      </BrowserRouter>
    </AuthProvider>
  );
}

export default App;