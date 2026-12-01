import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { TextFormField, VN_PHONE_REGEX } from '../components/FormField';
import { Button, CenteredActionLink } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { useFormServerErrors } from '../hooks/useFormServerErrors';
import { useDocumentTitle, useI18n } from '../i18n/I18nContext';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';

export function ForgotPasswordPage() {
  const navigate = useNavigate();
  const { t } = useI18n();
  useDocumentTitle(t('forgotPassword.pageTitle'));

  const { forgotPassword, loading, clearAlerts } = useAuth();
  const { fieldErrors, applyApiError, clearFieldError, clearAllFieldErrors } = useFormServerErrors();
  const [phoneNumber, setPhoneNumber] = useState('');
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
      await forgotPassword(phoneNumber);
      navigate('/reset-password');
    } catch (err) {
      applyApiError(err, formRef.current);
    }
  };

  return (
    <AuthLayout kicker={t('forgotPassword.kicker')} heading={t('forgotPassword.heading')}>
      <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
        <TextFormField
          type="tel"
          id="forgot-phone"
          name="phoneNumber"
          label={t('forgotPassword.phoneLabel')}
          value={phoneNumber}
          onChange={(e) => {
            setPhoneNumber(e.target.value);
            clearFieldError('phoneNumber');
          }}
          autoComplete="username"
          inputMode="tel"
          spellCheck={false}
          enterKeyHint="done"
          pattern={VN_PHONE_REGEX}
          errorId="forgot-phone-error"
          errorText={t('validation.phoneInvalid')}
          serverError={fieldErrors.phoneNumber}
          serverFieldName="phoneNumber"
          required
        />

        <Button type="submit" variant="primary" disabled={loading}>
          {loading ? t('forgotPassword.submitting') : t('forgotPassword.submit')}
        </Button>

        <CenteredActionLink to="/login" onClick={clearAlerts}>
          {t('forgotPassword.backToLogin')}
        </CenteredActionLink>
      </form>
    </AuthLayout>
  );
}
