import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from 'react';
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
import { translateForLanguage, useI18n } from '../i18n/I18nContext';
import { getStoredLanguage, type Language } from '../i18n/types';
import type {
  AuthResponse,
  DeviceSwitchPrompt,
  DeviceTransferChallenge,
  DeviceTransferCode,
  OtpChallenge,
} from '../types/auth';
import { getOrCreateDeviceId, getReadableDeviceName, rotateSimulatedDeviceId } from '../utils/device';

const TOKEN_STORAGE_KEY = 'shanchi_tokens';

const HIDDEN_VALIDATION_FIELDS = new Set([
  'deviceId',
  'deviceName',
  'challengeId',
  'transferChallengeId',
  'confirmationId',
  'refreshToken',
]);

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
 * Extracts a localized user-facing error message from an API or network failure.
 * Prioritizes hidden-field validation errors when inputs cannot display them inline.
 */
export function extractApiErrorMessage(err: unknown, lang: Language = getStoredLanguage()): string {
  if (err instanceof ApiError) {
    if (err.fieldErrors && Object.keys(err.fieldErrors).length > 0) {
      for (const hiddenField of HIDDEN_VALIDATION_FIELDS) {
        if (err.fieldErrors[hiddenField]) {
          return err.fieldErrors[hiddenField];
        }
      }
      return err.message || Object.values(err.fieldErrors)[0];
    }
    return err.message;
  }
  return translateForLanguage(lang, 'api.networkError');
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const { lang, t } = useI18n();
  const [deviceId, setDeviceId] = useState<string>(() => getOrCreateDeviceId());
  const deviceName = getReadableDeviceName();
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

  const prevLangRef = useRef<Language>(lang);

  useEffect(() => {
    if (prevLangRef.current === lang) return;
    prevLangRef.current = lang;
    if (!tokens?.accessToken) return;
    void fetchCurrentUser(tokens.accessToken, deviceId)
      .then((me) => setSession((prev) => (prev ? { ...prev, ...me } : me)))
      .catch(() => {
        // Silent language sync; regular polling/refresh handles expiry
      });
  }, [deviceId, lang, tokens]);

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
      setErrorBanner(extractApiErrorMessage(err, lang));
      throw err;
    },
    [clearLocalSession, lang],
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
      t('layout.simulateDeviceSuccess', {
        deviceName: deviceName || t('common.unknownDevice'),
      }),
    );
  }, [deviceName, t]);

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
          deviceName,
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
    [clearAlerts, deviceId, deviceName, handleError, persistAuthenticatedSession],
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
      setSuccessBanner(t('confirmDeviceSwitch.cancelledBanner'));
    }
  }, [clearAlerts, pendingDeviceSwitch, t]);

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
          deviceName,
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
        setSuccessBanner(res.message || t('register.successFallback'));
        return res.status;
      } catch (err) {
        return handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, deviceId, deviceName, handleError, persistAuthenticatedSession, t],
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
          setSuccessBanner(res.message || t('verifyOtp.registerSuccessFallback'));
        } else if (completedMode === 'device-switch') {
          setSuccessBanner(res.message || t('verifyOtp.switchSuccessFallback'));
        } else {
          setSuccessBanner(res.message || t('verifyOtp.deviceSuccessFallback'));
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
    [clearAlerts, handleError, pendingOtp, persistAuthenticatedSession, t],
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
        setSuccessBanner(res.message || t('verifyDeviceTransfer.successFallback'));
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
    [clearAlerts, handleError, pendingDeviceTransfer, persistAuthenticatedSession, t],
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
      setSuccessBanner(t('verifyDeviceTransfer.cancelledBanner'));
    }
  }, [clearAlerts, pendingDeviceTransfer, t]);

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
      setSuccessBanner(t('verifyOtp.resendSuccess'));
    } catch (err) {
      handleError(err);
    } finally {
      setLoading(false);
    }
  }, [clearAlerts, handleError, pendingOtp, t]);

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
        const res = await confirmPasswordReset({
          challengeId: resetChallenge.challengeId,
          otp: otp.trim(),
          newPassword,
        });
        setPrefilledPhone(resetPhone);
        setResetChallenge(null);
        setSuccessBanner(res.message || t('resetPassword.successFallback'));
      } catch (err) {
        handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, handleError, resetChallenge, resetPhone, t],
  );

  const refreshTokens = useCallback(async () => {
    if (!tokens?.refreshToken) return;
    clearAlerts();
    setLoading(true);
    try {
      const refreshed = await refreshSession(tokens.refreshToken, deviceId);
      persistAuthenticatedSession(refreshed);
      setSuccessBanner(refreshed.message || t('session.refreshedFallback'));
    } catch (err) {
      handleError(err);
    } finally {
      setLoading(false);
    }
  }, [clearAlerts, deviceId, handleError, persistAuthenticatedSession, t, tokens]);

  const checkMe = useCallback(async () => {
    if (!tokens?.accessToken) return;
    clearAlerts();
    setLoading(true);
    try {
      const me = await fetchCurrentUser(tokens.accessToken, deviceId);
      setSession((prev) => (prev ? { ...prev, ...me } : me));
      setSuccessBanner(t('security.checkMeSuccess'));
    } catch (err) {
      handleError(err);
    } finally {
      setLoading(false);
    }
  }, [clearAlerts, deviceId, handleError, t, tokens]);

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
          setSuccessBanner(t('transferDialog.generateSuccess'));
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
    [clearAlerts, clearLocalSession, deviceId, handleError, t, tokens],
  );

  const revokeDevice = useCallback(
    async (targetId: string) => {
      if (!tokens?.accessToken) return;
      clearAlerts();
      setLoading(true);
      try {
        const res = await revokeTrustedDevice(tokens.accessToken, targetId, deviceId);
        const me = await fetchCurrentUser(tokens.accessToken, deviceId);
        setSession((prev) => (prev ? { ...prev, ...me } : me));
        setSuccessBanner(res.message || t('security.revokeSuccessFallback'));
      } catch (err) {
        handleError(err);
      } finally {
        setLoading(false);
      }
    },
    [clearAlerts, deviceId, handleError, t, tokens],
  );

  const logout = useCallback(async () => {
    clearAlerts();
    setLoading(true);
    let logoutMessage = '';
    try {
      if (tokens?.refreshToken) {
        const res = await logoutSession(tokens.refreshToken);
        logoutMessage = res.message;
      }
    } finally {
      clearLocalSession();
      setLoading(false);
      setSuccessBanner(logoutMessage || t('session.loggedOutFallback'));
    }
  }, [clearAlerts, clearLocalSession, t, tokens]);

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
