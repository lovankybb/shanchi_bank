export interface UserSummary {
  id: string;
  keycloakId: string;
  phoneNumber: string;
  fullName: string;
  status: string;
  kycLevel: number;
  nfcVerified: boolean;
  roles: string[];
}

export interface BankAccount {
  accountNumber: string;
  accountType: string;
  balance: number;
  currency: string;
  status: string;
  createdAt: string;
}

export interface BoundDevice {
  id: string;
  deviceId: string;
  deviceName: string | null;
  trusted: boolean;
  currentDevice: boolean;
  lastSignedInAt: string;
  createdAt: string;
}

export interface OtpChallenge {
  challengeId: string;
  maskedPhone: string | null;
  expiresInSeconds: number;
  webOtpDomain?: string;
  devOtp?: string | null;
}

export interface AuthResponse {
  status:
    | 'REGISTER_OTP_REQUIRED'
    | 'REGISTERED'
    | 'LOGIN_OTP_REQUIRED'
    | 'DEVICE_VERIFICATION_REQUIRED'
    | 'AUTHENTICATED'
    | 'REFRESHED';
  message?: string;
  tokenType?: string;
  accessToken?: string;
  refreshToken?: string;
  expiresIn?: number;
  refreshExpiresIn?: number;
  user?: UserSummary;
  accounts?: BankAccount[];
  devices?: BoundDevice[];
  challenge?: OtpChallenge;
}

export interface ApiErrorPayload {
  status?: number;
  errorCode?: string;
  message?: string;
  fieldErrors?: Record<string, string>;
}
