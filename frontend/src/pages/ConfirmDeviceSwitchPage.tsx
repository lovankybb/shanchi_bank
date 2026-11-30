import { useEffect, useRef } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { AlertBanner, Button } from '../components/ui';
import { useAuth } from '../context/AuthContext';

function formatDateTime(iso?: string | null): string {
  if (!iso) return 'Chưa rõ';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return 'Chưa rõ';
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(d);
}

export function ConfirmDeviceSwitchPage() {
  const navigate = useNavigate();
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
    <AuthLayout kicker="Device Switch" heading="NEW DEVICE" showDeviceBar={false}>
      <section
        ref={sectionRef}
        tabIndex={-1}
        aria-labelledby="device-switch-title"
        className="flex flex-col gap-5 focus:outline-none"
      >
        <AlertBanner variant="info">
          <h2 id="device-switch-title" className="mb-1 text-sm font-bold text-heading">
            Phát hiện đăng nhập từ thiết bị mới
          </h2>
          <p className="text-[0.84rem] text-secondary">
            Tài khoản của bạn hiện đang liên kết với thiết bị khác. Nếu chuyển sang thiết bị mới, bạn cần xác thực OTP và thiết bị cũ sẽ bị{' '}
            <strong className="text-heading">hủy liên kết &amp; đăng xuất</strong>.
          </p>
        </AlertBanner>

        <dl className="flex flex-col gap-3 rounded-lg border border-[#ececec] bg-[#fafafa] p-3.5 text-[0.84rem]">
          <div className="flex flex-col gap-1 border-b border-[#ebebeb] pb-3">
            <dt className="text-xs font-semibold uppercase tracking-[0.04em] text-muted">
              Thiết bị cũ đang liên kết
            </dt>
            <dd className="flex flex-col gap-1 text-heading">
              <strong>{currentDevice.deviceName || 'Không xác định'}</strong>
              <span className="text-xs text-secondary">
                Đăng nhập gần nhất: {formatDateTime(currentDevice.lastSignedInAt)}
              </span>
            </dd>
          </div>

          <div className="flex flex-col gap-1">
            <dt className="text-xs font-semibold uppercase tracking-[0.04em] text-muted">
              Thiết bị mới hiện tại
            </dt>
            <dd className="flex flex-col gap-1 text-heading">
              <strong>{newDevice.deviceName || 'Không xác định'}</strong>
            </dd>
          </div>
        </dl>

        <div className="flex flex-col gap-2.5">
          <Button type="button" variant="primary" disabled={loading} onClick={handleConfirm}>
            {loading ? 'Đang gửi mã OTP...' : 'Đổi sang thiết bị mới & Gửi OTP'}
          </Button>
          <Button type="button" variant="secondary" disabled={loading} onClick={handleCancel}>
            Hủy, giữ thiết bị cũ
          </Button>
        </div>
      </section>
    </AuthLayout>
  );
}
