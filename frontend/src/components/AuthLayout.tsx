import type { ReactNode } from 'react';
import { useAuth } from '../context/AuthContext';
import { useI18n } from '../i18n/I18nContext';
import { BrandHeader } from './BrandHeader';
import { LanguageSwitcher } from './LanguageSwitcher';
import { AuthAlerts, Button } from './ui';

interface AuthLayoutProps {
  kicker: string;
  heading: string;
  showDeviceBar?: boolean;
  children: ReactNode;
}

export function AuthLayout({ kicker, heading, showDeviceBar = true, children }: AuthLayoutProps) {
  const { errorBanner, successBanner, deviceName, rotateDevice } = useAuth();
  const { t } = useI18n();

  return (
    <main className="flex min-h-screen flex-col items-center justify-center px-4 pt-6 pb-9">
      <div className="w-full max-w-[420px] rounded-[20px] bg-surface px-5 py-7 shadow-frame">
        <div className="mb-3 flex justify-end">
          <LanguageSwitcher />
        </div>

        <BrandHeader kicker={kicker} heading={heading} />

        <AuthAlerts errorBanner={errorBanner} successBanner={successBanner} />

        <div className="rounded-[6px] border border-[#f1f1f1] bg-surface px-5 py-6 shadow-card">
          {children}
        </div>

        {showDeviceBar && (
          <div className="mt-[18px] flex items-center justify-between gap-2.5 border-t border-dashed border-[#e5e5e5] pt-3.5 text-xs text-secondary">
            <div>
              {t('layout.authDeviceLabel')}{' '}
              <span className="font-medium text-heading">{deviceName || t('common.unknownDevice')}</span>
            </div>
            <Button variant="pill" onClick={rotateDevice}>
              {t('layout.simulateNewDevice')}
            </Button>
          </div>
        )}
      </div>
    </main>
  );
}
