import { useEffect, useRef, useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { TextFormField } from '../components/FormField';
import { OtpChallengeBanner } from '../components/OtpChallengeBanner';
import { PasswordField } from '../components/PasswordField';
import { Button, CenteredActionLink } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';

export function ResetPasswordPage() {
  const navigate = useNavigate();
  const { resetChallenge, resetPassword, loading, clearAlerts } = useAuth();
  const [otp, setOtp] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const formRef = useRef<HTMLFormElement | null>(null);

  useEffect(() => {
    if (!formRef.current) return;
    return attachAccessibleValidation(formRef.current);
  }, []);

  if (!resetChallenge) {
    return <Navigate to="/forgot-password" replace />;
  }

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!validateFormOrFocusFirst(e.currentTarget)) return;

    try {
      await resetPassword(otp, newPassword);
      navigate('/login');
    } catch {
      // Error banner is handled by AuthContext
    }
  };

  return (
    <AuthLayout kicker="Security Check" heading="RESET PASSWORD">
      <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
        <OtpChallengeBanner challenge={resetChallenge} onFillDevOtp={setOtp}>
          Nhập mã OTP gửi tới <strong>{resetChallenge.maskedPhone}</strong> và mật khẩu mới.
        </OtpChallengeBanner>

        <TextFormField
          type="text"
          id="reset-otp"
          name="otp"
          label="Mã OTP (6 số)"
          variant="otp"
          value={otp}
          onChange={(e) => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
          inputMode="numeric"
          autoComplete="one-time-code"
          pattern="\d{6}"
          maxLength={6}
          enterKeyHint="next"
          errorId="reset-otp-error"
          errorText="Mã OTP phải gồm đúng 6 chữ số."
          required
        />

        <PasswordField
          id="reset-new-password"
          name="new-password"
          label="Mật khẩu mới"
          value={newPassword}
          onChange={setNewPassword}
          autoComplete="new-password"
          enterKeyHint="done"
          enforceComplexity
          errorId="reset-password-error"
          errorText="Mật khẩu mới chưa đáp ứng yêu cầu bảo mật."
        />

        <Button type="submit" variant="primary" disabled={loading}>
          {loading ? 'Đang cập nhật...' : 'Reset password'}
        </Button>

        <CenteredActionLink to="/login" uppercase onClick={clearAlerts}>
          HỦY
        </CenteredActionLink>
      </form>
    </AuthLayout>
  );
}
