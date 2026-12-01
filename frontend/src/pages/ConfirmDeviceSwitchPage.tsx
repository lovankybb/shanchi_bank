import { useEffect, useRef } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { AlertBanner, Button } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { useDocumentTitle, useI18n } from '../i18n/I18nContext';
import { formatDateTime } from '../utils/format';

export function ConfirmDeviceSwitchPage() {
  const navigate = useNavigate();
  const { lang, t } = useI18n();
  useDocumentTitle(t('confirmDeviceSwitch.pageTitle'));

  const { pendingDeviceSwitch, pendingOtp, loading, confirmPendingDeviceSwitch, cancelPendingDeviceSwitch } = useAuth();
  const sectionRef = useRef<HTMLElement | null>(null);

  useEffect(() => {
    sectionRef.current?.focus();
  }, [pendingDeviceSwitch?.confirmationId]);

  if (!pendingDeviceSwitch) {
    if (pendingOtp) {
      return <Navigate to="/verify-otp" replace />;
    }
    return <Navigate to="/login" replace />;
  }

  const { currentDevice, newDevice } = pendingDeviceSwitch;

  const handleConfirm = async () => {
    try {
      await confirmPendingDeviceSwitch();
      navigate('/verify-otp');
    } catch {
      // Error banner and expired-state cleanup are handled by AuthContext
    }
  };

  const handleCancel = async () => {
    await cancelPendingDeviceSwitch();
    navigate('/login');
  };

  return (
    <AuthLayout kicker={t('confirmDeviceSwitch.kicker')} heading={t('confirmDeviceSwitch.heading')} showDeviceBar={false}>
      <section
        ref={sectionRef}
        tabIndex={-1}
        aria-labelledby="device-switch-title"
        className="flex flex-col gap-5 focus:outline-none"
      >
        <AlertBanner variant="info">
          <h2 id="device-switch-title" className="mb-1 text-sm font-bold text-heading">
            {t('confirmDeviceSwitch.alertTitle')}
          </h2>
          <p className="text-[0.84rem] text-secondary">
            {t('confirmDeviceSwitch.alertBodyBefore')}{' '}
            <strong className="text-heading">{t('confirmDeviceSwitch.alertBodyEmphasis')}</strong>.
          </p>
        </AlertBanner>

        <dl className="flex flex-col gap-3 rounded-lg border border-[#ececec] bg-[#fafafa] p-3.5 text-[0.84rem]">
          <div className="flex flex-col gap-1 border-b border-[#ebebeb] pb-3">
            <dt className="text-xs font-semibold uppercase tracking-[0.04em] text-muted">
              {t('confirmDeviceSwitch.currentDeviceLabel')}
            </dt>
            <dd className="flex flex-col gap-1 text-heading">
              <strong>{currentDevice.deviceName || t('common.unknownDevice')}</strong>
              <span className="text-xs text-secondary">
                {t('confirmDeviceSwitch.lastSignedInPrefix')}{' '}
                {formatDateTime(currentDevice.lastSignedInAt, t('confirmDeviceSwitch.unknownTime'), lang)}
              </span>
            </dd>
          </div>

          <div className="flex flex-col gap-1">
            <dt className="text-xs font-semibold uppercase tracking-[0.04em] text-muted">
              {t('confirmDeviceSwitch.newDeviceLabel')}
            </dt>
            <dd className="flex flex-col gap-1 text-heading">
              <strong>{newDevice.deviceName || t('common.unknownDevice')}</strong>
            </dd>
          </div>
        </dl>

        <div className="flex flex-col gap-2.5">
          <Button type="button" variant="primary" disabled={loading} onClick={handleConfirm}>
            {loading ? t('confirmDeviceSwitch.confirmingButton') : t('confirmDeviceSwitch.confirmButton')}
          </Button>
          <Button type="button" variant="secondary" disabled={loading} onClick={handleCancel}>
            {t('confirmDeviceSwitch.cancelButton')}
          </Button>
        </div>
      </section>
    </AuthLayout>
  );
}
