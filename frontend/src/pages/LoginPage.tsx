import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { TextFormField, VN_PHONE_REGEX } from '../components/FormField';
import { PasswordField } from '../components/PasswordField';
import { Button, CenteredActionLink } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';

export function LoginPage() {
  const navigate = useNavigate();
  const { login, loading, prefilledPhone, clearAlerts } = useAuth();

  const [phoneNumber, setPhoneNumber] = useState(prefilledPhone);
  const [password, setPassword] = useState('');
  const formRef = useRef<HTMLFormElement | null>(null);

  useEffect(() => {
    if (prefilledPhone && !phoneNumber) {
      setPhoneNumber(prefilledPhone);
    }
  }, [prefilledPhone, phoneNumber]);

  useEffect(() => {
    if (!formRef.current) return;
    return attachAccessibleValidation(formRef.current);
  }, []);

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!validateFormOrFocusFirst(e.currentTarget)) return;

    try {
      const status = await login(phoneNumber, password);
      setPassword('');
      if (status === 'DEVICE_SWITCH_CONFIRMATION_REQUIRED') {
        navigate('/confirm-device-switch');
      } else if (status === 'DEVICE_VERIFICATION_REQUIRED') {
        navigate('/verify-otp');
      } else {
        navigate('/dashboard');
      }
    } catch {
      // Error banner is handled by AuthContext
    }
  };

  return (
    <AuthLayout kicker="Hello !" heading="WELCOME BACK">
      <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
        <TextFormField
          type="tel"
          id="login-phone"
          name="phoneNumber"
          label="Số điện thoại"
          value={phoneNumber}
          onChange={(e) => setPhoneNumber(e.target.value)}
          autoComplete="username"
          inputMode="tel"
          spellCheck={false}
          autoCapitalize="off"
          autoCorrect="off"
          enterKeyHint="next"
          pattern={VN_PHONE_REGEX}
          errorId="login-phone-error"
          errorText="Nhập số điện thoại Việt Nam hợp lệ (vd: 0912345678)."
          required
        />

        <PasswordField
          id="login-password"
          name="password"
          label="Mật khẩu"
          value={password}
          onChange={setPassword}
          autoComplete="current-password"
          enterKeyHint="done"
          errorId="login-password-error"
          errorText="Vui lòng nhập mật khẩu."
        />

        <CenteredActionLink to="/forgot-password" onClick={clearAlerts}>
          Forgot Password
        </CenteredActionLink>

        <Button type="submit" variant="primary" disabled={loading}>
          {loading ? 'Đang đăng nhập...' : 'Log in'}
        </Button>

        <CenteredActionLink to="/register" uppercase onClick={clearAlerts}>
          SIGN UP
        </CenteredActionLink>
      </form>
    </AuthLayout>
  );
}
