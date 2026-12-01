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

export interface DeviceSwitchDeviceInfo {
  deviceName: string | null;
  lastSignedInAt: string | null;
}

export interface DeviceSwitchPrompt {
  confirmationId: string;
  expiresInSeconds: number;
  currentDevice: DeviceSwitchDeviceInfo;
  newDevice: DeviceSwitchDeviceInfo;
}

export interface DeviceTransferChallenge {
  transferChallengeId: string;
  expiresInSeconds: number;
  currentDeviceName: string;
  newDeviceName: string;
}

export interface PendingTransferNotice {
  newDeviceName: string;
  requestedAt: string | null;
  expiresInSeconds: number;
}

export interface DeviceTransferCode {
  code: string;
  expiresInSeconds: number;
  expiresAt: string;
}

export interface AuthResponse {
  status:
    | 'REGISTER_OTP_REQUIRED'
    | 'REGISTERED'
    | 'DEVICE_SWITCH_CONFIRMATION_REQUIRED'
    | 'DEVICE_VERIFICATION_REQUIRED'
    | 'DEVICE_TRANSFER_CODE_REQUIRED'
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
  deviceSwitch?: DeviceSwitchPrompt;
  deviceTransfer?: DeviceTransferChallenge;
  pendingTransfer?: PendingTransferNotice;
}

export interface ApiErrorPayload {
  status?: number;
  errorCode?: string;
  message?: string;
  fieldErrors?: Record<string, string>;
}
