import { useState } from 'react';
import { DeviceTransferDialog } from '../components/DeviceTransferDialog';
import { AlertBanner, Badge, Button, DashboardCard } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import type { BoundDevice } from '../types/auth';
import { formatDateTime, formatRemainingSeconds } from '../utils/format';

/**
 * Dedicated security & device management page housing Digital OTP device transfer, trusted devices, and account security summary.
 */
export function SecurityPage() {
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
            An toàn &amp; Quyền truy cập
          </p>
          <h1 className="font-serif text-[2rem] font-bold leading-tight text-heading">
            Bảo mật &amp; Thiết bị
          </h1>
          <p className="mt-1.5 text-[0.88rem] text-secondary">
            Quản lý thiết bị tin cậy, cấp mã đổi thiết bị Digital OTP và cài đặt bảo mật tài khoản.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          <Badge tone="success">{trustedDeviceCount} thiết bị tin cậy</Badge>
          {pendingTransfer && <Badge tone="warning">Có yêu cầu đổi thiết bị</Badge>}
        </div>
      </section>

      <div className="grid grid-cols-1 items-start gap-6 min-[961px]:grid-cols-[minmax(0,1.35fr)_minmax(0,1fr)]">
        <div className="flex flex-col gap-6">
          <DashboardCard
            title="Digital OTP — Đổi thiết bị"
            headerRight={
              <Badge tone={hasActiveCode ? 'warning' : 'neutral'}>
                {hasActiveCode ? 'Mã đang hiệu lực' : 'Smart OTP PIN'}
              </Badge>
            }
          >
            <div className="flex flex-col gap-4">
              {pendingTransfer ? (
                <AlertBanner variant="info" className="mb-0">
                  Đang có yêu cầu chuyển quyền truy cập sang thiết bị{' '}
                  <strong>{pendingTransfer.newDeviceName || 'Không xác định'}</strong>. Nhấn{' '}
                  <strong>Lấy mã đổi thiết bị</strong> và nhập Mã PIN Smart OTP để cấp mã xác nhận.
                </AlertBanner>
              ) : (
                <p className="text-[0.84rem] leading-relaxed text-secondary">
                  Mỗi tài khoản Shanchi Bank chỉ liên kết với một thiết bị tin cậy tại một thời điểm. Khi đăng nhập trên
                  thiết bị mới, bạn cần xác thực Smart OTP PIN tại đây để phát hành mã chuyển giao 6 số.
                </p>
              )}

              {hasActiveCode && (
                <div className="flex flex-wrap items-center justify-between gap-3 rounded-[10px] border border-dashed border-[#d97706] bg-[#fffbeb] px-4 py-3 text-[0.84rem] text-[#92400e]">
                  <span>
                    Mã xác thực 1 lần đang hiệu lực • Còn{' '}
                    <strong>{formatRemainingSeconds(transferCodeRemainingSeconds)}</strong>
                  </span>
                  <Button variant="pill" onClick={() => setTransferDialogOpen(true)}>
                    Xem mã
                  </Button>
                </div>
              )}

              <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-[1fr_auto]">
                <Button
                  variant="primary"
                  disabled={loading}
                  onClick={() => setTransferDialogOpen(true)}
                >
                  {hasActiveCode ? 'Xem mã đổi thiết bị' : 'Lấy mã đổi thiết bị'}
                </Button>
                <Button variant="secondary" className="sm:px-5" disabled={loading} onClick={checkMe}>
                  Kiểm tra yêu cầu
                </Button>
              </div>
            </div>
          </DashboardCard>

          <DashboardCard
            title={`Thiết bị tin cậy (${trustedDeviceCount})`}
            headerRight={<span className="text-[0.82rem] text-muted">Liên kết thiết bị</span>}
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
        </div>

        <aside className="flex flex-col gap-6">
          <DashboardCard title="Lớp bảo vệ tài khoản" headerRight={<Badge tone="success">Đã kích hoạt</Badge>}>
            <dl className="flex flex-col gap-2.5">
              <div className="flex items-center justify-between gap-3 border-b border-[#f0f0f0] pb-2.5">
                <dt className="text-xs text-muted">Mật khẩu đăng nhập</dt>
                <dd className="text-[0.84rem] font-medium text-heading">Đã thiết lập</dd>
              </div>
              <div className="flex items-center justify-between gap-3 border-b border-[#f0f0f0] pb-2.5">
                <dt className="text-xs text-muted">Smart OTP PIN</dt>
                <dd className="text-[0.84rem] font-medium text-heading">Đã thiết lập (6 số)</dd>
              </div>
              <div className="flex items-center justify-between gap-3">
                <dt className="text-xs text-muted">Xác thực chip NFC</dt>
                <dd className="text-[0.84rem] font-medium text-heading">
                  {user?.nfcVerified ? 'Đã xác thực' : 'Chưa thực hiện'}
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
