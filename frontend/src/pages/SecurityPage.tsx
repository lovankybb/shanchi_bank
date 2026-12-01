import { useState } from 'react';
import { DeviceTransferDialog } from '../components/DeviceTransferDialog';
import { AlertBanner, Badge, Button, DashboardCard } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { useDocumentTitle, useI18n } from '../i18n/I18nContext';
import type { BoundDevice } from '../types/auth';
import { formatDateTime, formatRemainingSeconds } from '../utils/format';

/**
 * Dedicated security & device management page housing Smart OTP device transfer, trusted devices, and account security summary.
 */
export function SecurityPage() {
  const { lang, t } = useI18n();
  useDocumentTitle(t('security.pageTitle'));

  const {
    session,
    loading,
    checkMe,
    revokeDevice,
    activeTransferCode,
    transferCodeRemainingSeconds,
  } = useAuth();

  const [transferDialogOpen, setTransferDialogOpen] = useState(false);

  if (!session) {
    return null;
  }

  const user = session.user;
  const devices: BoundDevice[] = session.devices || [];
  const trustedDeviceCount = devices.filter((dev) => dev.trusted).length;
  const pendingTransfer = session.pendingTransfer;
  const hasActiveCode = Boolean(activeTransferCode) && transferCodeRemainingSeconds > 0;

  return (
    <div id="security" className="flex flex-col gap-6">
      <section className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="mb-1 text-xs font-semibold uppercase tracking-[0.08em] text-muted">
            {t('security.eyebrow')}
          </p>
          <h1 className="font-serif text-[2rem] font-bold leading-tight text-heading">
            {t('security.heading')}
          </h1>
          <p className="mt-1.5 text-[0.88rem] text-secondary">
            {t('security.subtitle')}
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          <Badge tone="success">{t('security.trustedBadge', { count: trustedDeviceCount })}</Badge>
          {pendingTransfer && <Badge tone="warning">{t('security.pendingBadge')}</Badge>}
        </div>
      </section>

      <div className="grid grid-cols-1 items-start gap-6 min-[961px]:grid-cols-[minmax(0,1.35fr)_minmax(0,1fr)]">
        <div className="flex flex-col gap-6">
          <DashboardCard
            title={t('security.transferCardTitle')}
            headerRight={
              <Badge tone={hasActiveCode ? 'warning' : 'neutral'}>
                {hasActiveCode ? t('security.codeActiveBadge') : t('security.codePinBadge')}
              </Badge>
            }
          >
            <div className="flex flex-col gap-4">
              {pendingTransfer ? (
                <AlertBanner variant="info" className="mb-0">
                  {t('security.pendingAlertBefore')}{' '}
                  <strong>{pendingTransfer.newDeviceName || t('common.unknownDevice')}</strong>.{' '}
                  {t('security.pendingAlertMiddle')} <strong>{t('security.pendingAlertAction')}</strong>{' '}
                  {t('security.pendingAlertAfter')}
                </AlertBanner>
              ) : (
                <p className="text-[0.84rem] leading-relaxed text-secondary">
                  {t('security.singleDeviceExplanation')}
                </p>
              )}

              {hasActiveCode && (
                <div className="flex flex-wrap items-center justify-between gap-3 rounded-[10px] border border-dashed border-[#d97706] bg-[#fffbeb] px-4 py-3 text-[0.84rem] text-[#92400e]">
                  <span>
                    {t('security.activeCodeBanner')}{' '}
                    <strong>{formatRemainingSeconds(transferCodeRemainingSeconds)}</strong>
                  </span>
                  <Button variant="pill" onClick={() => setTransferDialogOpen(true)}>
                    {t('security.viewCode')}
                  </Button>
                </div>
              )}

              <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-[1fr_auto]">
                <Button
                  variant="primary"
                  disabled={loading}
                  onClick={() => setTransferDialogOpen(true)}
                >
                  {hasActiveCode ? t('security.viewTransferCode') : t('security.getTransferCode')}
                </Button>
                <Button variant="secondary" className="sm:px-5" disabled={loading} onClick={checkMe}>
                  {t('security.checkRequests')}
                </Button>
              </div>
            </div>
          </DashboardCard>

          <DashboardCard
            title={t('security.trustedCardTitle', { count: trustedDeviceCount })}
            headerRight={<span className="text-[0.82rem] text-muted">{t('security.trustedCardSubtitle')}</span>}
          >
            {devices.length === 0 ? (
              <p className="text-[0.82rem] text-muted">{t('security.noDevices')}</p>
            ) : (
              <div className="flex flex-col">
                {devices.map((dev) => (
                  <div
                    key={dev.id}
                    className="flex items-center justify-between gap-3 py-3 text-[0.84rem] first:pt-0 not-first:border-t not-first:border-[#efefef]"
                  >
                    <div>
                      <div className="mb-[3px] flex flex-wrap items-center gap-1.5">
                        <strong>{dev.deviceName || t('common.unknownDevice')}</strong>
                        {dev.trusted && <Badge tone="success">{t('security.badgeLinked')}</Badge>}
                        {dev.currentDevice && <Badge tone="success">{t('security.badgeCurrent')}</Badge>}
                        {!dev.trusted && <Badge>{t('security.badgeUnlinked')}</Badge>}
                      </div>
                      <div className="text-[0.76rem] text-secondary">
                        {t('security.lastSignedInPrefix')} {formatDateTime(dev.lastSignedInAt, '—', lang)}
                      </div>
                    </div>
                    {dev.trusted && !dev.currentDevice && (
                      <Button variant="pill" disabled={loading} onClick={() => revokeDevice(dev.id)}>
                        {t('security.revokeButton')}
                      </Button>
                    )}
                  </div>
                ))}
              </div>
            )}
          </DashboardCard>
        </div>

        <aside className="flex flex-col gap-6">
          <DashboardCard
            title={t('security.protectionCardTitle')}
            headerRight={<Badge tone="success">{t('security.protectionActiveBadge')}</Badge>}
          >
            <dl className="flex flex-col gap-2.5">
              <div className="flex items-center justify-between gap-3 border-b border-[#f0f0f0] pb-2.5">
                <dt className="text-xs text-muted">{t('security.loginPasswordLabel')}</dt>
                <dd className="text-[0.84rem] font-medium text-heading">{t('security.loginPasswordStatus')}</dd>
              </div>
              <div className="flex items-center justify-between gap-3 border-b border-[#f0f0f0] pb-2.5">
                <dt className="text-xs text-muted">{t('security.smartOtpPinLabel')}</dt>
                <dd className="text-[0.84rem] font-medium text-heading">{t('security.smartOtpPinStatus')}</dd>
              </div>
              <div className="flex items-center justify-between gap-3">
                <dt className="text-xs text-muted">{t('security.nfcChipLabel')}</dt>
                <dd className="text-[0.84rem] font-medium text-heading">
                  {user?.nfcVerified ? t('dashboard.nfcDone') : t('dashboard.nfcPending')}
                </dd>
              </div>
            </dl>
          </DashboardCard>
        </aside>
      </div>

      <DeviceTransferDialog open={transferDialogOpen} onClose={() => setTransferDialogOpen(false)} />
    </div>
  );
}
