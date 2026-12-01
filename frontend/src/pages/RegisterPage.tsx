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

export function RegisterPage() {
  const navigate = useNavigate();
  const { t } = useI18n();
  useDocumentTitle(t('register.pageTitle'));

  const { register, loading, clearAlerts } = useAuth();
  const { fieldErrors, applyApiError, clearFieldError, clearAllFieldErrors } = useFormServerErrors();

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
    clearAllFieldErrors();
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
    } catch (err) {
      applyApiError(err, formRef.current);
    }
  };

  return (
    <AuthLayout kicker={t('register.kicker')} heading={t('register.heading')}>
      <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
        <TextFormField
          type="text"
          id="reg-fullname"
          name="fullName"
          label={t('register.fullNameLabel')}
          value={fullName}
          onChange={(e) => {
            setFullName(e.target.value);
            clearFieldError('fullName');
          }}
          autoComplete="name"
          enterKeyHint="next"
          minLength={2}
          maxLength={100}
          errorId="reg-fullname-error"
          errorText={t('validation.fullNameInvalid')}
          serverError={fieldErrors.fullName}
          serverFieldName="fullName"
          required
        />

        <TextFormField
          type="tel"
          id="reg-phone"
          name="phoneNumber"
          label={t('register.phoneLabel')}
          hint={t('register.phoneHint')}
          hintId="reg-phone-hint"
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
          errorId="reg-phone-error"
          errorText={t('validation.phoneInvalid')}
          serverError={fieldErrors.phoneNumber}
          serverFieldName="phoneNumber"
          required
        />

        <PasswordField
          id="reg-password"
          name="new-password"
          label={t('register.passwordLabel')}
          value={password}
          onChange={(val) => {
            setPassword(val);
            clearFieldError('password');
          }}
          autoComplete="new-password"
          enterKeyHint="next"
          enforceComplexity
          errorId="reg-password-error"
          errorText={t('validation.passwordComplexity')}
          serverError={fieldErrors.password}
          serverFieldName="password"
        />

        <TextFormField
          type="password"
          id="reg-pin"
          name="pinCode"
          label={t('register.pinLabel')}
          hint={t('register.pinHint')}
          hintId="reg-pin-hint"
          value={pinCode}
          onChange={(e) => {
            setPinCode(e.target.value.replace(/\D/g, '').slice(0, 6));
            clearFieldError('pinCode');
          }}
          inputMode="numeric"
          autoComplete="off"
          enterKeyHint="next"
          pattern="\d{6}"
          maxLength={6}
          errorId="reg-pin-error"
          errorText={t('validation.pinSixDigits')}
          serverError={fieldErrors.pinCode}
          serverFieldName="pinCode"
          required
        />

        <TextFormField
          type="text"
          id="reg-account"
          name="accountNumber"
          label={t('register.accountLabel')}
          hint={t('register.accountHint')}
          hintId="reg-account-hint"
          value={accountNumber}
          onChange={(e) => {
            setAccountNumber(e.target.value.replace(/\D/g, '').slice(0, 10));
            clearFieldError('accountNumber');
          }}
          inputMode="numeric"
          autoComplete="off"
          enterKeyHint="done"
          pattern="\d{10}"
          maxLength={10}
          errorId="reg-account-error"
          errorText={t('validation.accountTenDigits')}
          serverError={fieldErrors.accountNumber}
          serverFieldName="accountNumber"
        />

        <Button type="submit" variant="primary" disabled={loading}>
          {loading ? t('register.submitting') : t('register.submit')}
        </Button>

        <CenteredActionLink to="/login" onClick={clearAlerts}>
          {t('register.loginPrompt')}
        </CenteredActionLink>
      </form>
    </AuthLayout>
  );
}
