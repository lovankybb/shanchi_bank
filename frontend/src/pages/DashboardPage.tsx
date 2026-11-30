import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { BrandEmblem } from '../components/BrandMark';
import { AuthAlerts, Badge, Button, DashboardCard } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import type { BoundDevice } from '../types/auth';

const NAV_ITEMS = [
  { href: '#overview', label: 'Tổng quan', active: true },
  { href: '#accounts', label: 'Tài khoản', active: false },
  { href: '#security', label: 'Keycloak & Thiết bị', active: false },
] as const;

function formatVnd(amount: number, currency: string): string {
  return new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: currency || 'VND',
  }).format(amount);
}

function formatDateTime(iso?: string): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '—';
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(d);
}

export function DashboardPage() {
  const navigate = useNavigate();
  const {
    session,
    deviceName,
    loading,
    errorBanner,
    successBanner,
    refreshTokens,
    checkMe,
    revokeDevice,
    logout,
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

  const kycStats = [
    { label: 'Cấp độ định danh', value: `Level ${user?.kycLevel ?? 0}` },
    { label: 'Xác thực chip NFC', value: user?.nfcVerified ? 'Đã xác thực' : 'Chưa thực hiện' },
    { label: 'Số điện thoại định danh', value: user?.phoneNumber || '—' },
  ];

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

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
    <div className="flex min-h-screen flex-col bg-page">
      <header className="sticky top-0 z-20 border-b border-[#e6e6e6] bg-white/94 backdrop-blur-sm">
        <div className="mx-auto flex w-full max-w-[1200px] items-center justify-between gap-5 px-4 py-3 sm:px-6 sm:py-3.5">
          <div className="flex items-center gap-3">
            <BrandEmblem size="sm" />
            <div>
              <div className="font-serif text-base font-bold tracking-[0.05em] text-heading">SHANCHI BANK</div>
              <div className="text-[0.74rem] text-muted">Internet Banking Portal</div>
            </div>
          </div>

          <nav className="hidden items-center gap-2 min-[961px]:flex" aria-label="Điều hướng chính">
            {NAV_ITEMS.map((item) => (
              <a
                key={item.href}
                href={item.href}
                className={`rounded-lg px-3.5 py-2 text-sm font-medium no-underline transition-colors focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2 ${
                  item.active ? 'bg-ink text-white' : 'text-secondary hover:bg-[#f2f2f2] hover:text-ink'
                }`}
              >
                {item.label}
              </a>
            ))}
          </nav>

          <div className="flex items-center gap-3.5">
            <div className="hidden flex-col items-end leading-tight sm:flex">
              <span className="text-[0.85rem] font-semibold text-heading">{user?.fullName || 'Khách hàng'}</span>
              <span className="text-xs text-muted">{user?.phoneNumber}</span>
            </div>
            <Button variant="outline" onClick={handleLogout} disabled={loading}>
              Đăng xuất
            </Button>
          </div>
        </div>
      </header>

      <main className="mx-auto w-full max-w-[1200px] px-4 pt-5 pb-10 sm:px-6 sm:pt-7 sm:pb-14" id="overview">
        <section className="mb-6 flex flex-wrap items-end justify-between gap-4">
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
            {(user?.roles || []).map((role) => (
              <Badge key={role}>{role}</Badge>
            ))}
          </div>
        </section>

        <AuthAlerts errorBanner={errorBanner} successBanner={successBanner} />

        <div className="grid grid-cols-1 items-start gap-6 min-[961px]:grid-cols-[minmax(0,1.45fr)_minmax(0,1fr)]">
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

            <DashboardCard
              title="Hồ sơ định danh & Hạn mức (eKYC)"
              headerRight={<Badge>{user?.kycLevel && user.kycLevel >= 1 ? 'Đạt chuẩn' : 'Cơ bản'}</Badge>}
            >
              <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-3">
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
          </div>

          <aside id="security" className="flex flex-col gap-6">
            <DashboardCard title="Phiên Keycloak OIDC" headerRight={<Badge tone="success">Authenticated</Badge>}>
              <dl className="mb-4 flex flex-col gap-2.5">
                <div className="flex flex-col gap-1 not-last:border-b not-last:border-[#f0f0f0] not-last:pb-2.5">
                  <dt className="text-xs text-muted">Realm / Client</dt>
                  <dd className="text-[0.84rem] text-heading">
                    <code>shanchi_realm</code> / <code>shanchi_be</code>
                  </dd>
                </div>
                <div className="flex flex-col gap-1 not-last:border-b not-last:border-[#f0f0f0] not-last:pb-2.5">
                  <dt className="text-xs text-muted">Keycloak Subject (sub)</dt>
                  <dd className="break-all font-mono text-[0.78rem] text-heading">{user?.keycloakId || 'N/A'}</dd>
                </div>
                <div className="flex flex-col gap-1 not-last:border-b not-last:border-[#f0f0f0] not-last:pb-2.5">
                  <dt className="text-xs text-muted">Thiết bị hiện tại</dt>
                  <dd className="text-[0.84rem] font-medium text-heading">
                    {currentDeviceDisplayName}
                  </dd>
                </div>
              </dl>

              <div className="mt-2.5 grid grid-cols-2 gap-2.5">
                <Button variant="secondary" disabled={loading} onClick={checkMe}>
                  Kiểm tra /auth/me
                </Button>
                <Button variant="secondary" disabled={loading} onClick={refreshTokens}>
                  Làm mới Token
                </Button>
              </div>
            </DashboardCard>

            <DashboardCard
              title={`Thiết bị tin cậy (${trustedDeviceCount})`}
              headerRight={<span className="text-[0.82rem] text-muted">Device Binding</span>}
            >
              {devices.length === 0 ? (
                <p className="text-[0.82rem] text-muted">Chưa có thiết bị nào được gắn kết.</p>
              ) : (
                <div className="flex flex-col">
                  {devices.map((dev) => (
                    <div
                      key={dev.id}
                      className="flex items-center justify-between gap-3 py-3 text-[0.84rem] first:pt-0 not-first:border-t not-first:border-[#efefef]"
                    >
                      <div>
                        <div className="mb-[3px] flex flex-wrap items-center gap-1.5">
                          <strong>{dev.deviceName || 'Không xác định'}</strong>
                          {dev.trusted && <Badge tone="success">Đang liên kết</Badge>}
                          {dev.currentDevice && <Badge tone="success">Hiện tại</Badge>}
                          {!dev.trusted && <Badge>Đã hủy liên kết</Badge>}
                        </div>
                        <div className="text-[0.76rem] text-secondary">
                          Đăng nhập: {formatDateTime(dev.lastSignedInAt)}
                        </div>
                      </div>
                      {dev.trusted && !dev.currentDevice && (
                        <Button variant="pill" disabled={loading} onClick={() => revokeDevice(dev.id)}>
                          Thu hồi
                        </Button>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </DashboardCard>
          </aside>
        </div>
      </main>
    </div>
  );
}
