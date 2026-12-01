import { translateForLanguage } from '../i18n/I18nContext';
import { getStoredLanguage } from '../i18n/types';
import type {
  ApiErrorPayload,
  AuthResponse,
  BoundDevice,
  DeviceTransferCode,
  OtpChallenge,
} from '../types/auth';

const API_BASE = '/api/v1';

export class ApiError extends Error {
  status: number;
  errorCode: string;
  fieldErrors?: Record<string, string>;

  constructor(status: number, errorCode: string, message: string, fieldErrors?: Record<string, string>) {
    super(message);
    this.status = status;
    this.errorCode = errorCode;
    this.fieldErrors = fieldErrors;
  }
}

function parseJsonSafe(text: string): unknown {
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const lang = getStoredLanguage();
  const response = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      'Accept-Language': lang,
      ...(options.headers || {}),
    },
  });

  const text = await response.text();
  const payload = parseJsonSafe(text);

  if (!response.ok) {
    const err = (payload && typeof payload === 'object' ? payload : {}) as ApiErrorPayload;
    throw new ApiError(
      response.status,
      err.errorCode || 'REQUEST_FAILED',
      err.message || translateForLanguage(lang, 'api.requestFailed', { status: response.status }),
      err.fieldErrors,
    );
  }

  return payload as T;
}

export function registerAccount(data: {
  phoneNumber: string;
  fullName: string;
  password: string;
  pinCode: string;
  deviceId: string;
  deviceName: string;
  accountNumber?: string;
}): Promise<AuthResponse> {
  return request<AuthResponse>('/auth/register', {
    method: 'POST',
    body: JSON.stringify(data),
  });
}

export function verifyRegistrationOtp(data: { challengeId: string; otp: string }): Promise<AuthResponse> {
  return request<AuthResponse>('/auth/register/verify', {
    method: 'POST',
    body: JSON.stringify(data),
  });
}

export function resendRegistrationOtp(challengeId: string): Promise<OtpChallenge> {
  return request<OtpChallenge>('/auth/register/resend', {
    method: 'POST',
    body: JSON.stringify({ challengeId }),
  });
}

export function loginWithPassword(data: {
  phoneNumber: string;
  password: string;
  deviceId: string;
  deviceName: string;
}): Promise<AuthResponse> {
  return request<AuthResponse>('/auth/login', {
    method: 'POST',
    body: JSON.stringify(data),
  });
}

export function verifyLoginOtp(data: { challengeId: string; otp: string }): Promise<AuthResponse> {
  return request<AuthResponse>('/auth/login/verify', {
    method: 'POST',
    body: JSON.stringify(data),
  });
}

export function confirmDeviceSwitch(confirmationId: string): Promise<AuthResponse> {
  return request<AuthResponse>('/auth/login/device-switch/confirm', {
    method: 'POST',
    body: JSON.stringify({ confirmationId }),
  });
}

export function cancelDeviceSwitch(confirmationId: string): Promise<{ message: string }> {
  return request<{ message: string }>('/auth/login/device-switch/cancel', {
    method: 'POST',
    body: JSON.stringify({ confirmationId }),
  });
}

export function verifyDeviceTransferCode(data: {
  transferChallengeId: string;
  transferCode: string;
}): Promise<AuthResponse> {
  return request<AuthResponse>('/auth/login/device-switch/verify-transfer', {
    method: 'POST',
    body: JSON.stringify(data),
  });
}

export function cancelDeviceTransfer(transferChallengeId: string): Promise<{ message: string }> {
  return request<{ message: string }>('/auth/login/device-switch/cancel-transfer', {
    method: 'POST',
    body: JSON.stringify({ transferChallengeId }),
  });
}

export function resendLoginOtp(challengeId: string): Promise<OtpChallenge> {
  return request<OtpChallenge>('/auth/login/resend', {
    method: 'POST',
    body: JSON.stringify({ challengeId }),
  });
}

export function refreshSession(refreshToken: string, deviceId: string): Promise<AuthResponse> {
  return request<AuthResponse>('/auth/refresh', {
    method: 'POST',
    headers: { 'X-Device-Id': deviceId },
    body: JSON.stringify({ refreshToken }),
  });
}

export function logoutSession(refreshToken: string): Promise<{ message: string }> {
  return request<{ message: string }>('/auth/logout', {
    method: 'POST',
    body: JSON.stringify({ refreshToken }),
  });
}

export function requestPasswordReset(phoneNumber: string): Promise<OtpChallenge> {
  return request<OtpChallenge>('/auth/forgot-password', {
    method: 'POST',
    body: JSON.stringify({ phoneNumber }),
  });
}

export function confirmPasswordReset(data: {
  challengeId: string;
  otp: string;
  newPassword: string;
}): Promise<{ message: string }> {
  return request<{ message: string }>('/auth/reset-password', {
    method: 'POST',
    body: JSON.stringify(data),
  });
}

export function fetchCurrentUser(accessToken: string, deviceId: string): Promise<AuthResponse> {
  return request<AuthResponse>('/auth/me', {
    method: 'GET',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'X-Device-Id': deviceId,
    },
  });
}

export function listDevices(accessToken: string, deviceId: string): Promise<BoundDevice[]> {
  return request<BoundDevice[]>('/devices', {
    method: 'GET',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'X-Device-Id': deviceId,
    },
  });
}

export function generateDeviceTransferCode(
  accessToken: string,
  deviceId: string,
  pinCode: string,
): Promise<DeviceTransferCode> {
  return request<DeviceTransferCode>('/devices/transfer-code', {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'X-Device-Id': deviceId,
    },
    body: JSON.stringify({ pinCode }),
  });
}

export function revokeTrustedDevice(
  accessToken: string,
  targetDeviceId: string,
  currentDeviceId?: string,
): Promise<{ message: string }> {
  return request<{ message: string }>(`/devices/${encodeURIComponent(targetDeviceId)}`, {
    method: 'DELETE',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      ...(currentDeviceId ? { 'X-Device-Id': currentDeviceId } : {}),
    },
  });
}
