import { Navigate, useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { OtpVerificationForm } from '../components/OtpVerificationForm';
import { useAuth, type OtpVerificationMode } from '../context/AuthContext';

const OTP_COPY: Record<OtpVerificationMode, { kicker: string; heading: string; description: string; backPath: string }> = {
  register: {
    kicker: 'Phone Verification',
    heading: 'VERIFY PHONE',
    description: 'Nhập mã OTP 6 chữ số để xác thực số điện thoại đăng ký tài khoản cho',
    backPath: '/register',
  },
  device: {
    kicker: 'Security Check',
    heading: 'VERIFY DEVICE',
    description: 'Tài khoản chưa có thiết bị tin cậy. Nhập mã OTP 6 chữ số để liên kết thiết bị này cho',
    backPath: '/login',
  },
  'device-switch': {
    kicker: 'Device Switch • Bước 1/2',
    heading: 'VERIFY PHONE OTP',
    description:
      'Bước 1/2: Nhập mã OTP 6 chữ số gửi về số điện thoại để tiếp tục bước xác thực trên thiết bị cũ cho',
    backPath: '/login',
  },
};

export function VerifyOtpPage() {
  const navigate = useNavigate();
  const { pendingOtp, pendingDeviceTransfer, loading, verifyPendingOtp, resendPendingOtp, clearPendingOtp, clearAlerts } =
    useAuth();

  if (!pendingOtp) {
    if (pendingDeviceTransfer) {
      return <Navigate to="/verify-device-transfer" replace />;
    }
    return <Navigate to="/login" replace />;
  }

  const copy = OTP_COPY[pendingOtp.mode];

  const handleVerify = async (otp: string) => {
    try {
      const nextStatus = await verifyPendingOtp(otp);
      if (nextStatus === 'DEVICE_TRANSFER_CODE_REQUIRED') {
        navigate('/verify-device-transfer');
      } else if (nextStatus) {
        navigate('/dashboard');
      }
    } catch {
      // Error banner is handled by AuthContext
    }
  };

  const handleBack = () => {
    clearAlerts();
    clearPendingOtp();
    navigate(copy.backPath);
  };

  return (
    <AuthLayout kicker={copy.kicker} heading={copy.heading}>
      <OtpVerificationForm
        challenge={pendingOtp.challenge}
        description={copy.description}
        loading={loading}
        onVerify={handleVerify}
        onResend={resendPendingOtp}
        onBack={handleBack}
      />
    </AuthLayout>
  );
}
