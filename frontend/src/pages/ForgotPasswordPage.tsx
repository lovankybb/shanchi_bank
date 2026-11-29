import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { TextFormField, VN_PHONE_REGEX } from '../components/FormField';
import { Button, CenteredActionLink } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';

export function ForgotPasswordPage() {
  const navigate = useNavigate();
  const { forgotPassword, loading, clearAlerts } = useAuth();
  const [phoneNumber, setPhoneNumber] = useState('');
  const formRef = useRef<HTMLFormElement | null>(null);

  useEffect(() => {
    if (!formRef.current) return;
    return attachAccessibleValidation(formRef.current);
  }, []);

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!validateFormOrFocusFirst(e.currentTarget)) return;

    try {
      await forgotPassword(phoneNumber);
      navigate('/reset-password');
    } catch {
      // Error banner is handled by AuthContext
    }
  };

  return (
    <AuthLayout kicker="Recovery" heading="FORGOT PASSWORD">
      <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
        <TextFormField
          type="tel"
          id="forgot-phone"
          name="phoneNumber"
          label="Số điện thoại đã đăng ký"
          value={phoneNumber}
          onChange={(e) => setPhoneNumber(e.target.value)}
          autoComplete="username"
          inputMode="tel"
          spellCheck={false}
          enterKeyHint="done"
          pattern={VN_PHONE_REGEX}
          errorId="forgot-phone-error"
          errorText="Nhập số điện thoại Việt Nam hợp lệ."
          required
        />

        <Button type="submit" variant="primary" disabled={loading}>
          {loading ? 'Đang gửi OTP...' : 'Gửi mã OTP'}
        </Button>

        <CenteredActionLink to="/login" uppercase onClick={clearAlerts}>
          QUAY LẠI ĐĂNG NHẬP
        </CenteredActionLink>
      </form>
    </AuthLayout>
  );
}
