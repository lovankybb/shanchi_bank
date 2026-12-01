import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { TextFormField, VN_PHONE_REGEX } from '../components/FormField';
import { PasswordField } from '../components/PasswordField';
import { Button, CenteredActionLink } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { useFormServerErrors } from '../hooks/useFormServerErrors';
import { useDocumentTitle, useI18n } from '../i18n/I18nContext';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';

export function LoginPage() {
  const navigate = useNavigate();
  const { t } = useI18n();
  useDocumentTitle(t('login.pageTitle'));

  const { login, loading, prefilledPhone, clearAlerts } = useAuth();
  const { fieldErrors, applyApiError, clearFieldError, clearAllFieldErrors } = useFormServerErrors();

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
    clearAllFieldErrors();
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
    } catch (err) {
      applyApiError(err, formRef.current);
    }
  };

  return (
    <AuthLayout kicker={t('login.kicker')} heading={t('login.heading')}>
      <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
        <TextFormField
          type="tel"
          id="login-phone"
          name="phoneNumber"
          label={t('login.phoneLabel')}
          value={phoneNumber}
          onChange={(e) => {
            setPhoneNumber(e.target.value);
            clearFieldError('phoneNumber');
          }}
          autoComplete="username"
          inputMode="tel"
          spellCheck={false}
          autoCapitalize="off"
          autoCorrect="off"
          enterKeyHint="next"
          pattern={VN_PHONE_REGEX}
          errorId="login-phone-error"
          errorText={t('validation.phoneInvalid')}
          serverError={fieldErrors.phoneNumber}
          serverFieldName="phoneNumber"
          required
        />

        <PasswordField
          id="login-password"
          name="password"
          label={t('login.passwordLabel')}
          value={password}
          onChange={(val) => {
            setPassword(val);
            clearFieldError('password');
          }}
          autoComplete="current-password"
          enterKeyHint="done"
          errorId="login-password-error"
          errorText={t('validation.passwordRequired')}
          serverError={fieldErrors.password}
          serverFieldName="password"
        />

        <CenteredActionLink to="/forgot-password" onClick={clearAlerts}>
          {t('login.forgotPassword')}
        </CenteredActionLink>

        <Button type="submit" variant="primary" disabled={loading}>
          {loading ? t('login.submitting') : t('login.submit')}
        </Button>

        <CenteredActionLink to="/register" onClick={clearAlerts}>
          {t('login.signUpPrompt')}
        </CenteredActionLink>
      </form>
    </AuthLayout>
  );
}
