import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import {
  ApiError,
  cancelDeviceSwitch,
  cancelDeviceTransfer,
  confirmDeviceSwitch,
  confirmPasswordReset,
  fetchCurrentUser,
  generateDeviceTransferCode,
  loginWithPassword,
  logoutSession,
  refreshSession,
  registerAccount,
  requestPasswordReset,
  resendLoginOtp,
  resendRegistrationOtp,
  revokeTrustedDevice,
  verifyDeviceTransferCode,
  verifyLoginOtp,
  verifyRegistrationOtp,
} from '../api/authApi';
import type {
  AuthResponse,
  DeviceSwitchPrompt,
  DeviceTransferChallenge,
  DeviceTransferCode,
  OtpChallenge,
} from '../types/auth';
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
  pendingDeviceTransfer: DeviceTransferChallenge | null;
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
  verifyPendingOtp: (otp: string) => Promise<AuthResponse['status'] | undefined>;
  resendPendingOtp: () => Promise<void>;
  clearPendingOtp: () => void;
  verifyPendingDeviceTransfer: (transferCode: string) => Promise<void>;
  cancelPendingDeviceTransfer: () => Promise<void>;
  forgotPassword: (phoneNumber: string) => Promise<void>;
  resetPassword: (otp: string, newPassword: string) => Promise<void>;
  refreshTokens: () => Promise<void>;
  checkMe: () => Promise<void>;
  refreshMeSilently: () => Promise<void>;
  activeTransferCode: DeviceTransferCode | null;
  transferCodeRemainingSeconds: number;
  clearActiveTransferCode: () => void;
  generateTransferCode: (
    pinCode: string,
    options?: { silentAlerts?: boolean },
  ) => Promise<DeviceTransferCode | null>;
  revokeDevice: (targetDeviceId: string) => Promise<void>;
  logout: () => Promise<void>;
}

/**
 * Extracts a user-facing Vietnamese error message from an API or network failure.
 */
export function extractApiErrorMessage(err: unknown): string {
  if (err instanceof ApiError) {
    if (err.fieldErrors && Object.keys(err.fieldErrors).length > 0) {
      const firstMsg = Object.values(err.fieldErrors)[0];
      return firstMsg || err.message;
    }
    return err.message;
  }
  return 'Không thể kết nối tới máy chủ. Vui lòng kiểm tra kết nối mạng và thử lại.';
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
  const [pendingDeviceTransfer, setPendingDeviceTransfer] = useState<DeviceTransferChallenge | null>(null);
  const [resetChallenge, setResetChallenge] = useState<OtpChallenge | null>(null);
  const [resetPhone, setResetPhone] = useState('');
  const [prefilledPhone, setPrefilledPhone] = useState('');
  const [activeTransferCode, setActiveTransferCode] = useState<DeviceTransferCode | null>(null);
  const [transferCodeRemainingSeconds, setTransferCodeRemainingSeconds] = useState(0);

  const clearAlerts = useCallback(() => {
    setErrorBanner(null);
    setSuccessBanner(null);
  }, []);

  const clearActiveTransferCode = useCallback(() => {
    setActiveTransferCode(null);
    setTransferCodeRemainingSeconds(0);
  }, []);

  const clearLocalSession = useCallback(() => {
    sessionStorage.removeItem(TOKEN_STORAGE_KEY);
    setTokens(null);
    setSession(null);
    clearActiveTransferCode();
  }, [clearActiveTransferCode]);

  const persistAuthenticatedSession = useCallback((res: AuthResponse) => {
    if (res.accessToken && res.refreshToken) {
      const nextTokens = { accessToken: res.accessToken, refreshToken: res.refreshToken };
      setTokens(nextTokens);
      sessionStorage.setItem(TOKEN_STORAGE_KEY, JSON.stringify(nextTokens));
    }
    setSession(res);
  }, []);

  const isSessionRevokedError = (err: unknown): err is ApiError =>
    err instanceof ApiError &&
    err.status === 401 &&
    (err.errorCode === 'DEVICE_NOT_TRUSTED' || err.errorCode === 'INVALID_REFRESH_TOKEN');

  const handleError = useCallback(
    (err: unknown): never => {
      if (isSessionRevokedError(err)) {
        clearLocalSession();
      }
      setErrorBanner(extractApiErrorMessage(err));
      throw err;
    },
    [clearLocalSession],
  );

  useEffect(() => {
    if (!activeTransferCode) {
      setTransferCodeRemainingSeconds(0);
      return;
    }
    const updateRemaining = () => {
      const expiresMs = new Date(activeTransferCode.expiresAt).getTime();
      const diff = Math.ceil((expiresMs - Date.now()) / 1000);
      if (Number.isNaN(diff) || diff <= 0) {
        clearActiveTransferCode();
        return;
      }
      setTransferCodeRemainingSeconds(diff);
    };
    updateRemaining();
    const timer = window.setInterval(updateRemaining, 1000);
    return () => window.clearInterval(timer);
  }, [activeTransferCode, clearActiveTransferCode]);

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
      setPendingDeviceTransfer(null);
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
        setSuccessBanner('Tạo tài khoản Shanchi Bank thành công!');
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
    async (otp: string): Promise<AuthResponse['status'] | undefined> => {
      if (!pendingOtp) return undefined;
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

        if (res.status === 'DEVICE_TRANSFER_CODE_REQUIRED' && res.deviceTransfer) {
          setPendingOtp(null);
          setPendingDeviceTransfer(res.deviceTransfer);
          return res.status;
        }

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
        return res.status;
      } catch (err) {
        if (
          err instanceof ApiError &&
          (err.errorCode === 'CHALLENGE_EXPIRED' || err.errorCode === 'OTP_MAX_ATTEMPTS')
        ) {
          setPendingOtp(null);
        }
        return handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, handleError, pendingOtp, persistAuthenticatedSession],
  );

  const verifyPendingDeviceTransfer = useCallback(
    async (transferCode: string) => {
      if (!pendingDeviceTransfer) return;
      clearAlerts();
      setLoading(true);
      try {
        const res = await verifyDeviceTransferCode({
          transferChallengeId: pendingDeviceTransfer.transferChallengeId,
          transferCode: transferCode.trim(),
        });
        setPendingDeviceTransfer(null);
        persistAuthenticatedSession(res);
        setSuccessBanner('Đã xác thực mã từ thiết bị cũ, hủy liên kết thiết bị cũ và đăng nhập thành công.');
      } catch (err) {
        if (
          err instanceof ApiError &&
          (err.errorCode === 'CHALLENGE_EXPIRED' || err.errorCode === 'OTP_MAX_ATTEMPTS')
        ) {
          setPendingDeviceTransfer(null);
        }
        handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, handleError, pendingDeviceTransfer, persistAuthenticatedSession],
  );

  const cancelPendingDeviceTransfer = useCallback(async () => {
    if (!pendingDeviceTransfer) return;
    clearAlerts();
    setLoading(true);
    const transferChallengeId = pendingDeviceTransfer.transferChallengeId;
    try {
      await cancelDeviceTransfer(transferChallengeId);
    } catch {
      // Ignore errors when cancelling an already-expired transfer session
    } finally {
      setPendingDeviceTransfer(null);
      setLoading(false);
      setSuccessBanner('Đã hủy chuyển thiết bị. Thiết bị cũ vẫn giữ nguyên liên kết.');
    }
  }, [clearAlerts, pendingDeviceTransfer]);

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
      setSuccessBanner('Đã gửi lại mã OTP mới.');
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
      setSuccessBanner('Đã làm mới phiên đăng nhập thành công.');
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
      setSuccessBanner('Đã cập nhật trạng thái tài khoản và thiết bị mới nhất.');
    } catch (err) {
      handleError(err);
    } finally {
      setLoading(false);
    }
  }, [clearAlerts, deviceId, handleError, tokens]);

  const refreshMeSilently = useCallback(async () => {
    if (!tokens?.accessToken) return;
    try {
      const me = await fetchCurrentUser(tokens.accessToken, deviceId);
      setSession((prev) => (prev ? { ...prev, ...me } : me));
    } catch (err) {
      if (isSessionRevokedError(err)) {
        clearLocalSession();
        setErrorBanner(err.message);
      }
    }
  }, [clearLocalSession, deviceId, tokens]);

  const generateTransferCode = useCallback(
    async (
      pinCode: string,
      options?: { silentAlerts?: boolean },
    ): Promise<DeviceTransferCode | null> => {
      if (!tokens?.accessToken) return null;
      if (!options?.silentAlerts) {
        clearAlerts();
      }
      setLoading(true);
      try {
        const res = await generateDeviceTransferCode(tokens.accessToken, deviceId, pinCode);
        setActiveTransferCode(res);
        if (!options?.silentAlerts) {
          setSuccessBanner('Đã tạo mã chuyển giao thiết bị mới. Vui lòng nhập mã này sang thiết bị mới.');
        }
        return res;
      } catch (err) {
        if (options?.silentAlerts) {
          if (isSessionRevokedError(err)) {
            clearLocalSession();
            setErrorBanner(err.message);
          }
          throw err;
        }
        return handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, clearLocalSession, deviceId, handleError, tokens],
  );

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
      clearLocalSession();
      setLoading(false);
      setSuccessBanner('Đã đăng xuất tài khoản thành công.');
    }
  }, [clearAlerts, clearLocalSession, tokens]);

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
        pendingDeviceTransfer,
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
        verifyPendingDeviceTransfer,
        cancelPendingDeviceTransfer,
        forgotPassword,
        resetPassword,
        refreshTokens,
        checkMe,
        refreshMeSilently,
        activeTransferCode,
        transferCodeRemainingSeconds,
        clearActiveTransferCode,
        generateTransferCode,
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
