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
  login: {
    kicker: 'Security Check',
    heading: 'VERIFY LOGIN',
    description: 'Nhập mã OTP 6 chữ số để xác thực số điện thoại khi đăng nhập cho',
    backPath: '/login',
  },
  device: {
    kicker: 'Security Check',
    heading: 'VERIFY DEVICE',
    description: 'Thiết bị hiện tại chưa được tin cậy. Nhập mã OTP 6 chữ số để gắn kết thiết bị cho',
    backPath: '/login',
  },
};

export function VerifyOtpPage() {
  const navigate = useNavigate();
  const { pendingOtp, loading, verifyPendingOtp, resendPendingOtp, clearPendingOtp, clearAlerts } = useAuth();

  if (!pendingOtp) {
    return <Navigate to="/login" replace />;
  }

  const copy = OTP_COPY[pendingOtp.mode];

  const handleVerify = async (otp: string) => {
    try {
      await verifyPendingOtp(otp);
      navigate('/dashboard');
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
