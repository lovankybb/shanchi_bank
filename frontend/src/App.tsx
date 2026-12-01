import type { ReactNode } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { BrandEmblem } from './components/BrandMark';
import { PortalLayout } from './components/PortalLayout';
import { AuthProvider, useAuth } from './context/AuthContext';
import { I18nProvider, useI18n } from './i18n/I18nContext';
import { DashboardPage } from './pages/DashboardPage';
import { ConfirmDeviceSwitchPage } from './pages/ConfirmDeviceSwitchPage';
import { ForgotPasswordPage } from './pages/ForgotPasswordPage';
import { LoginPage } from './pages/LoginPage';
import { RegisterPage } from './pages/RegisterPage';
import { ResetPasswordPage } from './pages/ResetPasswordPage';
import { SecurityPage } from './pages/SecurityPage';
import { VerifyDeviceTransferPage } from './pages/VerifyDeviceTransferPage';
import { VerifyOtpPage } from './pages/VerifyOtpPage';

function SessionInitializingScreen() {
  const { t } = useI18n();
  return (
    <main className="flex min-h-screen flex-col items-center justify-center bg-page px-4" role="status" aria-live="polite">
      <div className="flex flex-col items-center gap-3 rounded-2xl bg-surface px-8 py-6 shadow-card">
        <BrandEmblem size="sm" />
        <p className="text-sm font-medium text-secondary">{t('common.loadingSession')}</p>
      </div>
    </main>
  );
}

function ProtectedRoute({ children }: { children: ReactNode }) {
  const { isAuthenticated, initializing } = useAuth();
  if (initializing) {
    return <SessionInitializingScreen />;
  }
  return isAuthenticated ? <>{children}</> : <Navigate to="/login" replace />;
}

function GuestOnlyRoute({ children }: { children: ReactNode }) {
  const { isAuthenticated, initializing } = useAuth();
  if (initializing) {
    return <SessionInitializingScreen />;
  }
  return isAuthenticated ? <Navigate to="/dashboard" replace /> : <>{children}</>;
}

function AppRoutes() {
  return (
    <Routes>
      <Route
        path="/login"
        element={
          <GuestOnlyRoute>
            <LoginPage />
          </GuestOnlyRoute>
        }
      />
      <Route
        path="/register"
        element={
          <GuestOnlyRoute>
            <RegisterPage />
          </GuestOnlyRoute>
        }
      />
      <Route
        path="/verify-otp"
        element={
          <GuestOnlyRoute>
            <VerifyOtpPage />
          </GuestOnlyRoute>
        }
      />
      <Route
        path="/confirm-device-switch"
        element={
          <GuestOnlyRoute>
            <ConfirmDeviceSwitchPage />
          </GuestOnlyRoute>
        }
      />
      <Route
        path="/verify-device-transfer"
        element={
          <GuestOnlyRoute>
            <VerifyDeviceTransferPage />
          </GuestOnlyRoute>
        }
      />
      <Route path="/verify-device" element={<Navigate to="/verify-otp" replace />} />
      <Route
        path="/forgot-password"
        element={
          <GuestOnlyRoute>
            <ForgotPasswordPage />
          </GuestOnlyRoute>
        }
      />
      <Route
        path="/reset-password"
        element={
          <GuestOnlyRoute>
            <ResetPasswordPage />
          </GuestOnlyRoute>
        }
      />
      <Route
        element={
          <ProtectedRoute>
            <PortalLayout />
          </ProtectedRoute>
        }
      >
        <Route path="/dashboard" element={<DashboardPage />} />
        <Route path="/security" element={<SecurityPage />} />
        <Route path="/devices" element={<Navigate to="/security" replace />} />
      </Route>
      <Route path="*" element={<Navigate to="/login" replace />} />
    </Routes>
  );
}

export default function App() {
  return (
    <BrowserRouter>
      <I18nProvider>
        <AuthProvider>
          <AppRoutes />
        </AuthProvider>
      </I18nProvider>
    </BrowserRouter>
  );
}
