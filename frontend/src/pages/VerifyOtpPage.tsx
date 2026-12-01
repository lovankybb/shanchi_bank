import { Navigate, useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { OtpVerificationForm } from '../components/OtpVerificationForm';
import { useAuth, type OtpVerificationMode } from '../context/AuthContext';
import { useDocumentTitle, useI18n } from '../i18n/I18nContext';

export function VerifyOtpPage() {
  const navigate = useNavigate();
  const { t } = useI18n();
  useDocumentTitle(t('verifyOtp.pageTitle'));

  const { pendingOtp, pendingDeviceTransfer, loading, verifyPendingOtp, resendPendingOtp, clearPendingOtp, clearAlerts } =
    useAuth();

  if (!pendingOtp) {
    if (pendingDeviceTransfer) {
      return <Navigate to="/verify-device-transfer" replace />;
    }
    return <Navigate to="/login" replace />;
  }

  const copyMap: Record<OtpVerificationMode, { kicker: string; heading: string; description: string; backPath: string }> = {
    register: {
      kicker: t('verifyOtp.registerKicker'),
      heading: t('verifyOtp.registerHeading'),
      description: t('verifyOtp.registerDescription'),
      backPath: '/register',
    },
    device: {
      kicker: t('verifyOtp.deviceKicker'),
      heading: t('verifyOtp.deviceHeading'),
      description: t('verifyOtp.deviceDescription'),
      backPath: '/login',
    },
    'device-switch': {
      kicker: t('verifyOtp.switchKicker'),
      heading: t('verifyOtp.switchHeading'),
      description: t('verifyOtp.switchDescription'),
      backPath: '/login',
    },
  };

  const copy = copyMap[pendingOtp.mode];

  const handleVerify = async (otp: string) => {
    const nextStatus = await verifyPendingOtp(otp);
    if (nextStatus === 'DEVICE_TRANSFER_CODE_REQUIRED') {
      navigate('/verify-device-transfer');
    } else if (nextStatus) {
      navigate('/dashboard');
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
