import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { TextFormField, VN_PHONE_REGEX } from '../components/FormField';
import { PasswordField } from '../components/PasswordField';
import { Button, CenteredActionLink } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';

export function RegisterPage() {
  const navigate = useNavigate();
  const { register, loading, clearAlerts } = useAuth();

  const [fullName, setFullName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [password, setPassword] = useState('');
  const [pinCode, setPinCode] = useState('');
  const [accountNumber, setAccountNumber] = useState('');

  const formRef = useRef<HTMLFormElement | null>(null);

  useEffect(() => {
    if (!formRef.current) return;
    return attachAccessibleValidation(formRef.current);
  }, []);

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!validateFormOrFocusFirst(e.currentTarget)) return;

    try {
      const status = await register({
        fullName,
        phoneNumber,
        password,
        pinCode,
        accountNumber,
      });
      setPassword('');
      setPinCode('');
      if (status === 'REGISTER_OTP_REQUIRED') {
        navigate('/verify-otp');
      } else {
        navigate('/dashboard');
      }
    } catch {
      // Error banner is handled by AuthContext
    }
  };

  return (
    <AuthLayout kicker="Welcome !" heading="CREATE ACCOUNT">
      <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
        <TextFormField
          type="text"
          id="reg-fullname"
          name="fullName"
          label="Họ và tên"
          value={fullName}
          onChange={(e) => setFullName(e.target.value)}
          autoComplete="name"
          enterKeyHint="next"
          minLength={2}
          maxLength={100}
          errorId="reg-fullname-error"
          errorText="Nhập họ và tên từ 2 ký tự trở lên."
          required
        />

        <TextFormField
          type="tel"
          id="reg-phone"
          name="phoneNumber"
          label="Số điện thoại"
          hint="Ví dụ: 0912345678 hoặc +84912345678"
          hintId="reg-phone-hint"
          value={phoneNumber}
          onChange={(e) => setPhoneNumber(e.target.value)}
          autoComplete="username"
          inputMode="tel"
          spellCheck={false}
          autoCapitalize="off"
          autoCorrect="off"
          enterKeyHint="next"
          pattern={VN_PHONE_REGEX}
          errorId="reg-phone-error"
          errorText="Số điện thoại Việt Nam không hợp lệ (10 số bắt đầu 03, 05, 07, 08, 09)."
          required
        />

        <PasswordField
          id="reg-password"
          name="new-password"
          label="Mật khẩu"
          value={password}
          onChange={setPassword}
          autoComplete="new-password"
          enterKeyHint="next"
          enforceComplexity
          errorId="reg-password-error"
          errorText="Mật khẩu chưa đạt đủ yêu cầu bảo mật ở trên."
        />

        <TextFormField
          type="password"
          id="reg-pin"
          name="pinCode"
          label="Mã PIN Smart OTP (6 số)"
          hint="Dùng cho xác thực giao dịch và Smart OTP."
          hintId="reg-pin-hint"
          value={pinCode}
          onChange={(e) => setPinCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
          inputMode="numeric"
          autoComplete="off"
          enterKeyHint="next"
          pattern="\d{6}"
          maxLength={6}
          errorId="reg-pin-error"
          errorText="Mã PIN phải gồm đúng 6 chữ số."
          required
        />

        <TextFormField
          type="text"
          id="reg-account"
          name="accountNumber"
          label="Số tài khoản mong muốn (tùy chọn)"
          hint="Để trống nếu muốn dùng số điện thoại làm số tài khoản."
          hintId="reg-account-hint"
          value={accountNumber}
          onChange={(e) => setAccountNumber(e.target.value)}
          spellCheck={false}
          autoCapitalize="characters"
          enterKeyHint="done"
          pattern="^[A-Za-z0-9]{6,30}$"
          errorId="reg-account-error"
          errorText="Số tài khoản chỉ gồm 6–30 ký tự chữ hoặc số."
        />

        <Button type="submit" variant="primary" disabled={loading}>
          {loading ? 'Đang tạo tài khoản...' : 'Create account'}
        </Button>

        <CenteredActionLink to="/login" uppercase onClick={clearAlerts}>
          ĐÃ CÓ TÀI KHOẢN? LOG IN
        </CenteredActionLink>
      </form>
    </AuthLayout>
  );
}
