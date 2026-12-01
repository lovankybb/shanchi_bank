import { useEffect, useRef, useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { TextFormField } from '../components/FormField';
import { AlertBanner, Button } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';

export function VerifyDeviceTransferPage() {
  const navigate = useNavigate();
  const {
    pendingDeviceTransfer,
    loading,
    verifyPendingDeviceTransfer,
    cancelPendingDeviceTransfer,
  } = useAuth();

  const [transferCode, setTransferCode] = useState('');
  const formRef = useRef<HTMLFormElement | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (!formRef.current) return;
    return attachAccessibleValidation(formRef.current);
  }, []);

  useEffect(() => {
    inputRef.current?.focus();
  }, [pendingDeviceTransfer?.transferChallengeId]);

  if (!pendingDeviceTransfer) {
    return <Navigate to="/login" replace />;
  }

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!validateFormOrFocusFirst(e.currentTarget)) return;

    try {
      await verifyPendingDeviceTransfer(transferCode);
      navigate('/dashboard');
    } catch {
      // Error banner and expired-session cleanup are handled by AuthContext
    }
  };

  const handleCancel = async () => {
    await cancelPendingDeviceTransfer();
    navigate('/login');
  };

  return (
    <AuthLayout kicker="Device Switch • Bước 2/2" heading="DIGITAL OTP" showDeviceBar={false}>
      <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
        <AlertBanner variant="info">
          <h2 className="mb-1 text-sm font-bold text-heading">
            Yêu cầu mã xác nhận từ thiết bị cũ
          </h2>
          <p className="text-[0.84rem] text-secondary">
            Vui lòng mở Shanchi Bank trên thiết bị cũ{' '}
            <strong className="text-heading">{pendingDeviceTransfer.currentDeviceName || 'Không xác định'}</strong>, vào
            mục <strong className="text-heading">Bảo mật &amp; Thiết bị</strong> → chọn{' '}
            <strong className="text-heading">Lấy mã đổi thiết bị</strong> và nhập{' '}
            <strong className="text-heading">Mã PIN Smart OTP</strong> để lấy mã cấp cho thiết bị mới{' '}
            <strong className="text-heading">{pendingDeviceTransfer.newDeviceName || 'Không xác định'}</strong>.
          </p>
        </AlertBanner>

        <TextFormField
          ref={inputRef}
          type="text"
          id="transfer-code"
          name="transferCode"
          label="Mã xác thực từ thiết bị cũ (6 số)"
          hint={`Hiệu lực phiên chuyển đổi: ${Math.floor(pendingDeviceTransfer.expiresInSeconds / 60)} phút.`}
          hintId="transfer-code-hint"
          variant="otp"
          inputMode="numeric"
          autoComplete="one-time-code"
          pattern="\d{6}"
          maxLength={6}
          enterKeyHint="done"
          errorId="transfer-code-error"
          errorText="Vui lòng nhập mã xác thực gồm đúng 6 chữ số từ thiết bị cũ."
          value={transferCode}
          onChange={(e) => setTransferCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
          required
        />

        <Button type="submit" variant="primary" disabled={loading}>
          {loading ? 'Đang kích hoạt thiết bị...' : 'Hoàn tất chuyển thiết bị'}
        </Button>

        <Button type="button" variant="secondary" disabled={loading} onClick={handleCancel}>
          Hủy chuyển thiết bị
        </Button>
      </form>
    </AuthLayout>
  );
}
