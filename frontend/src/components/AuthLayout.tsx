import type { ReactNode } from 'react';
import { useAuth } from '../context/AuthContext';
import { BrandHeader } from './BrandHeader';
import { AuthAlerts, Button } from './ui';

interface AuthLayoutProps {
  kicker: string;
  heading: string;
  showDeviceBar?: boolean;
  children: ReactNode;
}

export function AuthLayout({ kicker, heading, showDeviceBar = true, children }: AuthLayoutProps) {
  const { errorBanner, successBanner, deviceName, rotateDevice } = useAuth();

  return (
    <main className="flex min-h-screen flex-col items-center justify-center px-4 pt-6 pb-9">
      <div className="w-full max-w-[420px] rounded-[20px] bg-surface px-5 py-7 shadow-frame">
        <BrandHeader kicker={kicker} heading={heading} />

        <AuthAlerts errorBanner={errorBanner} successBanner={successBanner} />

        <div className="rounded-[6px] border border-[#f1f1f1] bg-surface px-5 py-6 shadow-card">
          {children}
        </div>

        {showDeviceBar && (
          <div className="mt-[18px] flex items-center justify-between gap-2.5 border-t border-dashed border-[#e5e5e5] pt-3.5 text-xs text-secondary">
            <div>
              Thiết bị: <span className="font-medium text-heading">{deviceName || 'Không xác định'}</span>
            </div>
            <Button variant="pill" onClick={rotateDevice}>
              Đổi thiết bị lạ
            </Button>
          </div>
        )}
      </div>
    </main>
  );
}
