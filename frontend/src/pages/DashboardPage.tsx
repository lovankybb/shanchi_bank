import { useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertBanner, Badge, DashboardCard } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { useDocumentTitle, useI18n } from '../i18n/I18nContext';
import type { BoundDevice } from '../types/auth';
import { formatDateTime, formatRemainingSeconds, formatVnd } from '../utils/format';

const HIDDEN_SYSTEM_ROLES = new Set(['offline_access', 'uma_authorization']);

function isDisplayableRole(role: string): boolean {
  return !HIDDEN_SYSTEM_ROLES.has(role) && !role.startsWith('default-roles-');
}

/**
 * Authenticated overview page focused on accounts, eKYC limits, and a compact security summary.
 */
export function DashboardPage() {
  const { lang, t } = useI18n();
  useDocumentTitle(t('dashboard.pageTitle'));

  const {
    session,
    deviceName,
    clearAlerts,
    activeTransferCode,
    transferCodeRemainingSeconds,
  } = useAuth();

  const [copiedAccount, setCopiedAccount] = useState<string | null>(null);

  if (!session) {
    return null;
  }

  const user = session.user;
  const accounts = session.accounts || [];
  const primaryAccount = accounts[0];
  const devices: BoundDevice[] = session.devices || [];
  const trustedDeviceCount = devices.filter((dev) => dev.trusted).length;
  const currentBoundDevice = devices.find((dev) => dev.currentDevice);
  const currentDeviceDisplayName = currentBoundDevice?.deviceName || deviceName || t('common.unknownDevice');
  const pendingTransfer = session.pendingTransfer;
  const hasActiveTransferCode = Boolean(activeTransferCode) && transferCodeRemainingSeconds > 0;

  const translateStatus = (status?: string) => {
    if (status === 'ACTIVE') return t('enums.status.ACTIVE');
    if (status === 'BLOCKED') return t('enums.status.BLOCKED');
    if (status === 'INACTIVE') return t('enums.status.INACTIVE');
    return status || t('enums.status.ACTIVE');
  };

  const translateAccountType = (accountType: string) => {
    if (accountType === 'PAYMENT') return t('enums.accountType.PAYMENT');
    if (accountType === 'SAVINGS') return t('enums.accountType.SAVINGS');
    return accountType;
  };

  const kycStats = [
    { label: t('dashboard.kycLevelLabel'), value: t('dashboard.kycLevelValue', { level: user?.kycLevel ?? 0 }) },
    { label: t('dashboard.nfcLabel'), value: user?.nfcVerified ? t('dashboard.nfcDone') : t('dashboard.nfcPending') },
    { label: t('dashboard.phoneLabel'), value: user?.phoneNumber || '—' },
  ];

  const handleCopyAccount = async (accountNumber: string) => {
    try {
      await navigator.clipboard.writeText(accountNumber);
      setCopiedAccount(accountNumber);
      window.setTimeout(() => setCopiedAccount(null), 2000);
    } catch {
      // Clipboard API unavailable
    }
  };

  return (
    <div id="overview" className="flex flex-col gap-6">
      <section className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="mb-1 font-serif text-[1.1rem] text-muted">{t('dashboard.greeting')}</p>
          <h1 className="font-serif text-[2rem] font-bold leading-tight text-heading">
            {user?.fullName || t('common.customerFallback')}
          </h1>
        </div>
        <div className="flex flex-wrap gap-2">
          <Badge tone={user?.status === 'BLOCKED' ? 'warning' : 'success'}>{translateStatus(user?.status)}</Badge>
          <Badge>{t('dashboard.kycBadge', { level: user?.kycLevel ?? 0 })}</Badge>
          <Badge>{user?.nfcVerified ? t('dashboard.nfcVerifiedBadge') : t('dashboard.nfcUnverifiedBadge')}</Badge>
          {(user?.roles || []).filter(isDisplayableRole).map((role) => (
            <Badge key={role}>{role}</Badge>
          ))}
        </div>
      </section>

      {pendingTransfer ? (
        <AlertBanner variant="info" className="mb-0 flex flex-wrap items-center justify-between gap-3">
          <div>
            {t('dashboard.pendingTransferText')}{' '}
            <strong>{pendingTransfer.newDeviceName || t('common.unknownDevice')}</strong>.{' '}
            {t('dashboard.pendingTransferTail')}
          </div>
          <Link
            to="/security"
            onClick={clearAlerts}
            className="inline-flex shrink-0 items-center rounded-lg bg-ink px-3.5 py-2 text-xs font-semibold text-white no-underline transition-colors hover:bg-ink-hover focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2"
          >
            {t('dashboard.goToSecurity')}
          </Link>
        </AlertBanner>
      ) : (
        hasActiveTransferCode && (
          <AlertBanner variant="info" className="mb-0 flex flex-wrap items-center justify-between gap-3">
            <div>
              {t('dashboard.activeCodeNotice')}{' '}
              <strong>{formatRemainingSeconds(transferCodeRemainingSeconds)}</strong>).
            </div>
            <Link
              to="/security"
              onClick={clearAlerts}
              className="inline-flex shrink-0 items-center rounded-lg border border-rule bg-surface px-3 py-1.5 text-xs font-semibold text-heading no-underline transition-colors hover:bg-[#f5f5f5] focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2"
            >
              {t('dashboard.viewInSecurity')}
            </Link>
          </AlertBanner>
        )
      )}

      <div className="grid grid-cols-1 items-start gap-6 min-[961px]:grid-cols-[minmax(0,1.55fr)_minmax(0,1fr)]">
        <div className="flex flex-col gap-6">
          <DashboardCard
            id="accounts"
            title={t('dashboard.accountsCardTitle')}
            headerRight={
              <span className="text-[0.82rem] text-muted">
                {t('dashboard.accountsCount', { count: accounts.length })}
              </span>
            }
          >
            {primaryAccount ? (
              <div className="grid grid-cols-1 gap-4">
                {accounts.map((acc) => (
                  <article
                    key={acc.accountNumber}
                    className="rounded-[14px] bg-[linear-gradient(135deg,#1b1b1b_0%,#383838_100%)] p-6 text-white shadow-bank-card"
                    aria-label={`${translateAccountType(acc.accountType)} ${acc.accountNumber}`}
                  >
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-[0.78rem] uppercase tracking-[0.08em] text-[#bdbdbd]">
                        {translateAccountType(acc.accountType)}
                      </span>
                      <span className="rounded-full bg-white/14 px-[9px] py-[3px] text-[0.72rem] font-semibold text-white">
                        {translateStatus(acc.status)}
                      </span>
                    </div>
                    <div className="mt-3.5 mb-5 text-[2rem] font-bold tracking-[-0.01em]">
                      {formatVnd(acc.balance, acc.currency, lang)}
                    </div>
                    <div className="flex flex-wrap items-center justify-between gap-2.5 text-[0.84rem] text-[#e2e2e2]">
                      <div className="flex items-center gap-2.5">
                        <span>
                          {t('dashboard.accountNumberPrefix')} {acc.accountNumber}
                        </span>
                        <button
                          type="button"
                          className="cursor-pointer rounded-md border border-white/30 bg-white/10 px-[9px] py-[3px] text-xs font-semibold text-white transition-colors hover:bg-white/20 focus-visible:outline-2 focus-visible:outline-white focus-visible:outline-offset-2"
                          onClick={() => handleCopyAccount(acc.accountNumber)}
                        >
                          {copiedAccount === acc.accountNumber ? t('common.copied') : t('common.copy')}
                        </button>
                      </div>
                      <span>
                        {t('dashboard.openedDatePrefix')} {formatDateTime(acc.createdAt, '—', lang)}
                      </span>
                    </div>
                  </article>
                ))}
              </div>
            ) : (
              <p className="text-[0.82rem] text-muted">{t('dashboard.noAccounts')}</p>
            )}
          </DashboardCard>
        </div>

        <aside className="flex flex-col gap-6">
          <DashboardCard
            title={t('dashboard.ekycCardTitle')}
            headerRight={
              <Badge>{user?.kycLevel && user.kycLevel >= 1 ? t('dashboard.ekycVerifiedBadge') : t('dashboard.ekycBasicBadge')}</Badge>
            }
          >
            <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-3 min-[961px]:grid-cols-1">
              {kycStats.map((stat) => (
                <div
                  key={stat.label}
                  className="flex flex-col gap-1.5 rounded-[10px] border border-[#ececec] bg-[#f9f9f9] p-3.5"
                >
                  <span className="text-[0.76rem] text-muted">{stat.label}</span>
                  <strong className="text-[0.95rem] text-heading">{stat.value}</strong>
                </div>
              ))}
            </div>
          </DashboardCard>

          <DashboardCard
            title={t('dashboard.securityCardTitle')}
            headerRight={
              <Badge tone={pendingTransfer ? 'warning' : 'success'}>
                {pendingTransfer ? t('dashboard.securityWaitingBadge') : t('dashboard.securityProtectedBadge')}
              </Badge>
            }
          >
            <dl className="mb-4 flex flex-col gap-2.5">
              <div className="flex items-center justify-between gap-3 border-b border-[#f0f0f0] pb-2.5">
                <dt className="text-xs text-muted">{t('dashboard.currentDeviceLabel')}</dt>
                <dd className="text-right text-[0.84rem] font-medium text-heading">{currentDeviceDisplayName}</dd>
              </div>
              <div className="flex items-center justify-between gap-3 border-b border-[#f0f0f0] pb-2.5">
                <dt className="text-xs text-muted">{t('dashboard.trustedDevicesLabel')}</dt>
                <dd className="text-right text-[0.84rem] font-medium text-heading">
                  {t('dashboard.trustedDevicesValue', { count: trustedDeviceCount })}
                </dd>
              </div>
              <div className="flex items-center justify-between gap-3">
                <dt className="text-xs text-muted">{t('dashboard.smartOtpLabel')}</dt>
                <dd className="text-right text-[0.84rem] font-medium text-heading">
                  {hasActiveTransferCode
                    ? t('dashboard.smartOtpRemaining', { time: formatRemainingSeconds(transferCodeRemainingSeconds) })
                    : t('dashboard.smartOtpPinSix')}
                </dd>
              </div>
            </dl>

            <Link
              to="/security"
              onClick={clearAlerts}
              className="inline-flex min-h-[42px] w-full items-center justify-center rounded-lg border border-subtle bg-surface px-4 text-[0.9rem] font-semibold text-heading no-underline transition-colors hover:bg-[#f6f6f6] focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2"
            >
              {t('dashboard.manageSecurityLink')}
            </Link>
          </DashboardCard>
        </aside>
      </div>
    </div>
  );
}
