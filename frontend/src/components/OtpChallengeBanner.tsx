import type { ReactNode } from 'react';
import type { OtpChallenge } from '../types/auth';
import { AlertBanner } from './ui';

interface OtpChallengeBannerProps {
  challenge: OtpChallenge;
  onFillDevOtp: (otp: string) => void;
  children: ReactNode;
}

/**
 * Info banner explaining an OTP challenge and providing dev OTP quick-fill when enabled.
 */
export function OtpChallengeBanner({ challenge, onFillDevOtp, children }: OtpChallengeBannerProps) {
  return (
    <AlertBanner variant="info">
      {children}
      {challenge.devOtp ? (
        <div className="mt-2 flex items-center justify-between gap-2 rounded-lg border border-dashed border-[#d97706] bg-[#fffbeb] px-3 py-2 text-[0.82rem] text-[#92400e]">
          <span>
            Dev OTP: <strong>{challenge.devOtp}</strong>
          </span>
          <button
            type="button"
            onClick={() => onFillDevOtp(challenge.devOtp || '')}
            className="cursor-pointer rounded-md border border-[#d97706] bg-[#fef3c7] px-2 py-1 text-[0.78rem] font-semibold text-[#78350f] transition-colors hover:bg-[#fde68a]"
          >
            Điền nhanh
          </button>
        </div>
      ) : (
        <div className="mt-1.5 text-[0.78rem] text-[#555]">
          Mã OTP hợp lệ đã được in trong log Backend (<code>[OTP-SMS]</code>).
        </div>
      )}
    </AlertBanner>
  );
}
