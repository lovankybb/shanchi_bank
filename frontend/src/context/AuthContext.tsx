import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import {
  ApiError,
  cancelDeviceSwitch,
  confirmDeviceSwitch,
  confirmPasswordReset,
  fetchCurrentUser,
  loginWithPassword,
  logoutSession,
  refreshSession,
  registerAccount,
  requestPasswordReset,
  resendLoginOtp,
  resendRegistrationOtp,
  revokeTrustedDevice,
  verifyLoginOtp,
  verifyRegistrationOtp,
} from '../api/authApi';
import type { AuthResponse, DeviceSwitchPrompt, OtpChallenge } from '../types/auth';
import { getOrCreateDeviceId, getReadableDeviceName, rotateSimulatedDeviceId } from '../utils/device';

const TOKEN_STORAGE_KEY = 'shanchi_tokens';

interface StoredTokens {
  accessToken: string;
  refreshToken: string;
}

export type OtpVerificationMode = 'register' | 'device' | 'device-switch';

export interface PendingOtpChallenge {
  mode: OtpVerificationMode;
  challenge: OtpChallenge;
}

interface AuthContextValue {
  deviceName: string;
  loading: boolean;
  initializing: boolean;
  errorBanner: string | null;
  successBanner: string | null;
  session: AuthResponse | null;
  isAuthenticated: boolean;
  pendingDeviceSwitch: DeviceSwitchPrompt | null;
  pendingOtp: PendingOtpChallenge | null;
  resetChallenge: OtpChallenge | null;
  resetPhone: string;
  prefilledPhone: string;
  clearAlerts: () => void;
  setErrorBanner: (msg: string | null) => void;
  setSuccessBanner: (msg: string | null) => void;
  rotateDevice: () => void;
  login: (phoneNumber: string, password: string) => Promise<AuthResponse['status']>;
  confirmPendingDeviceSwitch: () => Promise<void>;
  cancelPendingDeviceSwitch: () => Promise<void>;
  register: (payload: {
    phoneNumber: string;
    fullName: string;
    password: string;
    pinCode: string;
    accountNumber?: string;
  }) => Promise<AuthResponse['status']>;
  verifyPendingOtp: (otp: string) => Promise<void>;
  resendPendingOtp: () => Promise<void>;
  clearPendingOtp: () => void;
  forgotPassword: (phoneNumber: string) => Promise<void>;
  resetPassword: (otp: string, newPassword: string) => Promise<void>;
  refreshTokens: () => Promise<void>;
  checkMe: () => Promise<void>;
  revokeDevice: (targetDeviceId: string) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [deviceId, setDeviceId] = useState<string>(() => getOrCreateDeviceId());
  const deviceName = getReadableDeviceName() || 'Không xác định';
  const [loading, setLoading] = useState(false);
  const [initializing, setInitializing] = useState(true);
  const [errorBanner, setErrorBanner] = useState<string | null>(null);
  const [successBanner, setSuccessBanner] = useState<string | null>(null);

  const [session, setSession] = useState<AuthResponse | null>(null);
  const [tokens, setTokens] = useState<StoredTokens | null>(null);
  const [pendingDeviceSwitch, setPendingDeviceSwitch] = useState<DeviceSwitchPrompt | null>(null);
  const [pendingOtp, setPendingOtp] = useState<PendingOtpChallenge | null>(null);
  const [resetChallenge, setResetChallenge] = useState<OtpChallenge | null>(null);
  const [resetPhone, setResetPhone] = useState('');
  const [prefilledPhone, setPrefilledPhone] = useState('');

  const clearAlerts = useCallback(() => {
    setErrorBanner(null);
    setSuccessBanner(null);
  }, []);

  const clearLocalSession = useCallback(() => {
    sessionStorage.removeItem(TOKEN_STORAGE_KEY);
    setTokens(null);
    setSession(null);
  }, []);

  const persistAuthenticatedSession = useCallback((res: AuthResponse) => {
    if (res.accessToken && res.refreshToken) {
      const nextTokens = { accessToken: res.accessToken, refreshToken: res.refreshToken };
      setTokens(nextTokens);
      sessionStorage.setItem(TOKEN_STORAGE_KEY, JSON.stringify(nextTokens));
    }
    setSession(res);
  }, []);

  const handleError = useCallback(
    (err: unknown): never => {
      if (err instanceof ApiError) {
        if (
          err.status === 401 &&
          (err.errorCode === 'DEVICE_NOT_TRUSTED' || err.errorCode === 'INVALID_REFRESH_TOKEN')
        ) {
          clearLocalSession();
        }
        if (err.fieldErrors && Object.keys(err.fieldErrors).length > 0) {
          const firstMsg = Object.values(err.fieldErrors)[0];
          setErrorBanner(firstMsg || err.message);
        } else {
          setErrorBanner(err.message);
        }
        throw err;
      }
      setErrorBanner('Không thể kết nối tới Backend API. Kiểm tra server tại cổng 8081.');
      throw err;
    },
    [clearLocalSession],
  );

  useEffect(() => {
    const raw = sessionStorage.getItem(TOKEN_STORAGE_KEY);
    if (!raw) {
      setInitializing(false);
      return;
    }

    let parsed: Partial<StoredTokens>;
    try {
      parsed = JSON.parse(raw) as Partial<StoredTokens>;
    } catch {
      sessionStorage.removeItem(TOKEN_STORAGE_KEY);
      setInitializing(false);
      return;
    }

    if (!parsed.accessToken || !parsed.refreshToken) {
      sessionStorage.removeItem(TOKEN_STORAGE_KEY);
      setInitializing(false);
      return;
    }

    const stored: StoredTokens = { accessToken: parsed.accessToken, refreshToken: parsed.refreshToken };
    fetchCurrentUser(stored.accessToken, deviceId)
      .then((me) => {
        setTokens(stored);
        setSession(me);
      })
      .catch(async (meErr) => {
        try {
          const refreshed = await refreshSession(stored.refreshToken, deviceId);
          persistAuthenticatedSession(refreshed);
        } catch (refreshErr) {
          sessionStorage.removeItem(TOKEN_STORAGE_KEY);
          if (refreshErr instanceof ApiError && refreshErr.errorCode === 'DEVICE_NOT_TRUSTED') {
            setErrorBanner(refreshErr.message);
          } else if (meErr instanceof ApiError && meErr.errorCode === 'DEVICE_NOT_TRUSTED') {
            setErrorBanner(meErr.message);
          }
        }
      })
      .finally(() => setInitializing(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const rotateDevice = useCallback(() => {
    const nextId = rotateSimulatedDeviceId();
    setDeviceId(nextId);
    setErrorBanner(null);
    setSuccessBanner(
      `Đã giả lập thiết bị mới (${deviceName}). Lần đăng nhập tới hệ thống sẽ hỏi xác nhận đổi thiết bị và yêu cầu OTP.`,
    );
  }, [deviceName]);

  const login = useCallback(
    async (phoneNumber: string, password: string) => {
      clearAlerts();
      setPendingOtp(null);
      setPendingDeviceSwitch(null);
      setLoading(true);
      try {
        const res = await loginWithPassword({
          phoneNumber: phoneNumber.trim(),
          password,
          deviceId,
          deviceName: getReadableDeviceName(),
        });

        if (res.status === 'DEVICE_SWITCH_CONFIRMATION_REQUIRED' && res.deviceSwitch) {
          setPendingDeviceSwitch(res.deviceSwitch);
          return res.status;
        }

        if (res.status === 'DEVICE_VERIFICATION_REQUIRED' && res.challenge) {
          setPendingOtp({
            mode: 'device',
            challenge: res.challenge,
          });
          return res.status;
        }

        persistAuthenticatedSession(res);
        return res.status;
      } catch (err) {
        return handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, deviceId, handleError, persistAuthenticatedSession],
  );

  const confirmPendingDeviceSwitch = useCallback(async () => {
    if (!pendingDeviceSwitch) return;
    clearAlerts();
    setLoading(true);
    try {
      const res = await confirmDeviceSwitch(pendingDeviceSwitch.confirmationId);
      setPendingDeviceSwitch(null);
      if (res.challenge) {
        setPendingOtp({
          mode: 'device-switch',
          challenge: res.challenge,
        });
      }
    } catch (err) {
      if (
        err instanceof ApiError &&
        (err.errorCode === 'CHALLENGE_EXPIRED' || err.errorCode === 'OTP_RATE_LIMIT_EXCEEDED')
      ) {
        setPendingDeviceSwitch(null);
      }
      handleError(err);
    } finally {
      setLoading(false);
    }
  }, [clearAlerts, handleError, pendingDeviceSwitch]);

  const cancelPendingDeviceSwitch = useCallback(async () => {
    if (!pendingDeviceSwitch) return;
    clearAlerts();
    setLoading(true);
    const confirmationId = pendingDeviceSwitch.confirmationId;
    try {
      await cancelDeviceSwitch(confirmationId);
    } catch {
      // Ignore errors when cancelling an already-expired switch confirmation
    } finally {
      setPendingDeviceSwitch(null);
      setLoading(false);
      setSuccessBanner('Đã hủy đổi thiết bị. Thiết bị cũ vẫn được giữ nguyên liên kết.');
    }
  }, [clearAlerts, pendingDeviceSwitch]);

  const register = useCallback(
    async (payload: {
      phoneNumber: string;
      fullName: string;
      password: string;
      pinCode: string;
      accountNumber?: string;
    }) => {
      clearAlerts();
      setLoading(true);
      try {
        const res = await registerAccount({
          phoneNumber: payload.phoneNumber.trim(),
          fullName: payload.fullName.trim(),
          password: payload.password,
          pinCode: payload.pinCode.trim(),
          deviceId,
          deviceName: getReadableDeviceName(),
          accountNumber: payload.accountNumber?.trim() || undefined,
        });

        if (res.status === 'REGISTER_OTP_REQUIRED' && res.challenge) {
          setPendingOtp({
            mode: 'register',
            challenge: res.challenge,
          });
          return res.status;
        }

        persistAuthenticatedSession(res);
        setSuccessBanner('Tạo tài khoản trên Keycloak & Shanchi Bank thành công!');
        return res.status;
      } catch (err) {
        return handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, deviceId, handleError, persistAuthenticatedSession],
  );

  const verifyPendingOtp = useCallback(
    async (otp: string) => {
      if (!pendingOtp) return;
      clearAlerts();
      setLoading(true);
      try {
        const payload = {
          challengeId: pendingOtp.challenge.challengeId,
          otp: otp.trim(),
        };
        const res =
          pendingOtp.mode === 'register'
            ? await verifyRegistrationOtp(payload)
            : await verifyLoginOtp(payload);

        const completedMode = pendingOtp.mode;
        setPendingOtp(null);
        persistAuthenticatedSession(res);
        if (completedMode === 'register') {
          setSuccessBanner('Xác thực số điện thoại và tạo tài khoản Shanchi Bank thành công!');
        } else if (completedMode === 'device-switch') {
          setSuccessBanner('Đã liên kết thiết bị mới và hủy liên kết thiết bị cũ thành công.');
        } else {
          setSuccessBanner('Xác thực thiết bị thành công và đã gắn kết làm thiết bị tin cậy.');
        }
      } catch (err) {
        handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, handleError, pendingOtp, persistAuthenticatedSession],
  );

  const resendPendingOtp = useCallback(async () => {
    if (!pendingOtp) return;
    clearAlerts();
    setLoading(true);
    try {
      const next =
        pendingOtp.mode === 'register'
          ? await resendRegistrationOtp(pendingOtp.challenge.challengeId)
          : await resendLoginOtp(pendingOtp.challenge.challengeId);
      setPendingOtp((prev) => (prev ? { ...prev, challenge: { ...prev.challenge, ...next } } : null));
      setSuccessBanner('Đã tạo lại mã OTP mới (xem trong log Backend).');
    } catch (err) {
      handleError(err);
    } finally {
      setLoading(false);
    }
  }, [clearAlerts, handleError, pendingOtp]);

  const clearPendingOtp = useCallback(() => {
    setPendingOtp(null);
  }, []);

  const forgotPassword = useCallback(
    async (phoneNumber: string) => {
      clearAlerts();
      setLoading(true);
      try {
        const cleanPhone = phoneNumber.trim();
        const chal = await requestPasswordReset(cleanPhone);
        setResetPhone(cleanPhone);
        setResetChallenge(chal);
      } catch (err) {
        handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, handleError],
  );

  const resetPassword = useCallback(
    async (otp: string, newPassword: string) => {
      if (!resetChallenge) return;
      clearAlerts();
      setLoading(true);
      try {
        await confirmPasswordReset({
          challengeId: resetChallenge.challengeId,
          otp: otp.trim(),
          newPassword,
        });
        setPrefilledPhone(resetPhone);
        setResetChallenge(null);
        setSuccessBanner('Đặt lại mật khẩu thành công. Bạn có thể đăng nhập bằng mật khẩu mới.');
      } catch (err) {
        handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, handleError, resetChallenge, resetPhone],
  );

  const refreshTokens = useCallback(async () => {
    if (!tokens?.refreshToken) return;
    clearAlerts();
    setLoading(true);
    try {
      const refreshed = await refreshSession(tokens.refreshToken, deviceId);
      persistAuthenticatedSession(refreshed);
      setSuccessBanner('Đã làm mới Access Token & Refresh Token qua Keycloak BFF.');
    } catch (err) {
      handleError(err);
    } finally {
      setLoading(false);
    }
  }, [clearAlerts, deviceId, handleError, persistAuthenticatedSession, tokens]);

  const checkMe = useCallback(async () => {
    if (!tokens?.accessToken) return;
    clearAlerts();
    setLoading(true);
    try {
      const me = await fetchCurrentUser(tokens.accessToken, deviceId);
      setSession((prev) => (prev ? { ...prev, ...me } : me));
      setSuccessBanner('Xác thực JWT tại /api/v1/auth/me hợp lệ!');
    } catch (err) {
      handleError(err);
    } finally {
      setLoading(false);
    }
  }, [clearAlerts, deviceId, handleError, tokens]);

  const revokeDevice = useCallback(
    async (targetId: string) => {
      if (!tokens?.accessToken) return;
      clearAlerts();
      setLoading(true);
      try {
        await revokeTrustedDevice(tokens.accessToken, targetId, deviceId);
        const me = await fetchCurrentUser(tokens.accessToken, deviceId);
        setSession((prev) => (prev ? { ...prev, ...me } : me));
        setSuccessBanner('Đã thu hồi quyền tin cậy của thiết bị.');
      } catch (err) {
        handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, deviceId, handleError, tokens],
  );

  const logout = useCallback(async () => {
    clearAlerts();
    setLoading(true);
    try {
      if (tokens?.refreshToken) {
        await logoutSession(tokens.refreshToken);
      }
    } finally {
      sessionStorage.removeItem(TOKEN_STORAGE_KEY);
      setTokens(null);
      setSession(null);
      setLoading(false);
      setSuccessBanner('Đã đăng xuất khỏi phiên Keycloak.');
    }
  }, [clearAlerts, tokens]);

  return (
    <AuthContext.Provider
      value={{
        deviceName,
        loading,
        initializing,
        errorBanner,
        successBanner,
        session,
        isAuthenticated: Boolean(session && tokens?.accessToken),
        pendingDeviceSwitch,
        pendingOtp,
        resetChallenge,
        resetPhone,
        prefilledPhone,
        clearAlerts,
        setErrorBanner,
        setSuccessBanner,
        rotateDevice,
        login,
        confirmPendingDeviceSwitch,
        cancelPendingDeviceSwitch,
        register,
        verifyPendingOtp,
        resendPendingOtp,
        clearPendingOtp,
        forgotPassword,
        resetPassword,
        refreshTokens,
        checkMe,
        revokeDevice,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
