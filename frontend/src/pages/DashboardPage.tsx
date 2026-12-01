import { useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertBanner, Badge, DashboardCard } from '../components/ui';
import { useAuth } from '../context/AuthContext';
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
  const currentDeviceDisplayName = currentBoundDevice?.deviceName || deviceName || 'Không xác định';
  const pendingTransfer = session.pendingTransfer;
  const hasActiveTransferCode = Boolean(activeTransferCode) && transferCodeRemainingSeconds > 0;

  const kycStats = [
    { label: 'Cấp độ định danh', value: `Level ${user?.kycLevel ?? 0}` },
    { label: 'Xác thực chip NFC', value: user?.nfcVerified ? 'Đã xác thực' : 'Chưa thực hiện' },
    { label: 'Số điện thoại định danh', value: user?.phoneNumber || '—' },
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
          <p className="mb-1 font-serif text-[1.1rem] text-muted">Xin chào,</p>
          <h1 className="font-serif text-[2rem] font-bold leading-tight text-heading">
            {user?.fullName || 'Shanchi User'}
          </h1>
        </div>
        <div className="flex flex-wrap gap-2">
          <Badge tone="success">{user?.status || 'ACTIVE'}</Badge>
          <Badge>KYC Level {user?.kycLevel ?? 0}</Badge>
          <Badge>{user?.nfcVerified ? 'NFC Verified' : 'Chưa quét NFC'}</Badge>
          {(user?.roles || []).filter(isDisplayableRole).map((role) => (
            <Badge key={role}>{role}</Badge>
          ))}
        </div>
      </section>

      {pendingTransfer ? (
        <AlertBanner variant="info" className="mb-0 flex flex-wrap items-center justify-between gap-3">
          <div>
            Đang có yêu cầu chuyển quyền truy cập sang thiết bị{' '}
            <strong>{pendingTransfer.newDeviceName || 'Không xác định'}</strong>. Vào mục{' '}
            <strong>Bảo mật &amp; Thiết bị</strong> để xác thực Smart OTP và cấp mã.
          </div>
          <Link
            to="/security"
            onClick={clearAlerts}
            className="inline-flex shrink-0 items-center rounded-lg bg-ink px-3.5 py-2 text-xs font-semibold text-white no-underline transition-colors hover:bg-ink-hover focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2"
          >
            Đi tới Bảo mật &amp; Thiết bị
          </Link>
        </AlertBanner>
      ) : (
        hasActiveTransferCode && (
          <AlertBanner variant="info" className="mb-0 flex flex-wrap items-center justify-between gap-3">
            <div>
              Mã đổi thiết bị Digital OTP đang hiệu lực (còn{' '}
              <strong>{formatRemainingSeconds(transferCodeRemainingSeconds)}</strong>).
            </div>
            <Link
              to="/security"
              onClick={clearAlerts}
              className="inline-flex shrink-0 items-center rounded-lg border border-rule bg-surface px-3 py-1.5 text-xs font-semibold text-heading no-underline transition-colors hover:bg-[#f5f5f5] focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2"
            >
              Xem trong Bảo mật &amp; Thiết bị
            </Link>
          </AlertBanner>
        )
      )}

      <div className="grid grid-cols-1 items-start gap-6 min-[961px]:grid-cols-[minmax(0,1.55fr)_minmax(0,1fr)]">
        <div className="flex flex-col gap-6">
          <DashboardCard
            id="accounts"
            title="Tài khoản thanh toán"
            headerRight={<span className="text-[0.82rem] text-muted">{accounts.length} tài khoản hoạt động</span>}
          >
            {primaryAccount ? (
              <div className="grid grid-cols-1 gap-4">
                {accounts.map((acc) => (
                  <article
                    key={acc.accountNumber}
                    className="rounded-[14px] bg-[linear-gradient(135deg,#1b1b1b_0%,#383838_100%)] p-6 text-white shadow-bank-card"
                    aria-label={`Tài khoản ${acc.accountNumber}`}
                  >
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-[0.78rem] uppercase tracking-[0.08em] text-[#bdbdbd]">
                        Tài khoản {acc.accountType}
                      </span>
                      <span className="rounded-full bg-white/14 px-[9px] py-[3px] text-[0.72rem] font-semibold text-white">
                        {acc.status}
                      </span>
                    </div>
                    <div className="mt-3.5 mb-5 text-[2rem] font-bold tracking-[-0.01em]">
                      {formatVnd(acc.balance, acc.currency)}
                    </div>
                    <div className="flex flex-wrap items-center justify-between gap-2.5 text-[0.84rem] text-[#e2e2e2]">
                      <div className="flex items-center gap-2.5">
                        <span>STK: {acc.accountNumber}</span>
                        <button
                          type="button"
                          className="cursor-pointer rounded-md border border-white/30 bg-white/10 px-[9px] py-[3px] text-xs font-semibold text-white transition-colors hover:bg-white/20 focus-visible:outline-2 focus-visible:outline-white focus-visible:outline-offset-2"
                          onClick={() => handleCopyAccount(acc.accountNumber)}
                        >
                          {copiedAccount === acc.accountNumber ? 'Đã chép' : 'Sao chép'}
                        </button>
                      </div>
                      <span>Mở ngày {formatDateTime(acc.createdAt)}</span>
                    </div>
                  </article>
                ))}
              </div>
            ) : (
              <p className="text-[0.82rem] text-muted">Chưa có tài khoản thanh toán.</p>
            )}
          </DashboardCard>
        </div>

        <aside className="flex flex-col gap-6">
          <DashboardCard
            title="Hồ sơ định danh & Hạn mức (eKYC)"
            headerRight={<Badge>{user?.kycLevel && user.kycLevel >= 1 ? 'Đạt chuẩn' : 'Cơ bản'}</Badge>}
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
            title="An toàn & Thiết bị tin cậy"
            headerRight={
              <Badge tone={pendingTransfer ? 'warning' : 'success'}>
                {pendingTransfer ? 'Chờ cấp mã' : 'Đang bảo vệ'}
              </Badge>
            }
          >
            <dl className="mb-4 flex flex-col gap-2.5">
              <div className="flex items-center justify-between gap-3 border-b border-[#f0f0f0] pb-2.5">
                <dt className="text-xs text-muted">Thiết bị hiện tại</dt>
                <dd className="text-right text-[0.84rem] font-medium text-heading">{currentDeviceDisplayName}</dd>
              </div>
              <div className="flex items-center justify-between gap-3 border-b border-[#f0f0f0] pb-2.5">
                <dt className="text-xs text-muted">Thiết bị tin cậy</dt>
                <dd className="text-right text-[0.84rem] font-medium text-heading">
                  {trustedDeviceCount} đang liên kết
                </dd>
              </div>
              <div className="flex items-center justify-between gap-3">
                <dt className="text-xs text-muted">Digital OTP</dt>
                <dd className="text-right text-[0.84rem] font-medium text-heading">
                  {hasActiveTransferCode
                    ? `Còn ${formatRemainingSeconds(transferCodeRemainingSeconds)}`
                    : 'Smart OTP PIN 6 số'}
                </dd>
              </div>
            </dl>

            <Link
              to="/security"
              onClick={clearAlerts}
              className="inline-flex min-h-[42px] w-full items-center justify-center rounded-lg border border-subtle bg-surface px-4 text-[0.9rem] font-semibold text-heading no-underline transition-colors hover:bg-[#f6f6f6] focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2"
            >
              Quản lý thiết bị &amp; Bảo mật
            </Link>
          </DashboardCard>
        </aside>
      </div>
    </div>
  );
}
