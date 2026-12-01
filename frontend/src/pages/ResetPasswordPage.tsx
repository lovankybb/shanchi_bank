import { useEffect, useRef, useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { TextFormField } from '../components/FormField';
import { OtpChallengeBanner } from '../components/OtpChallengeBanner';
import { PasswordField } from '../components/PasswordField';
import { Button, CenteredActionLink } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { useFormServerErrors } from '../hooks/useFormServerErrors';
import { useDocumentTitle, useI18n } from '../i18n/I18nContext';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';

export function ResetPasswordPage() {
  const navigate = useNavigate();
  const { t } = useI18n();
  useDocumentTitle(t('resetPassword.pageTitle'));

  const { resetChallenge, resetPassword, loading, clearAlerts } = useAuth();
  const { fieldErrors, applyApiError, clearFieldError, clearAllFieldErrors } = useFormServerErrors();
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
    clearAllFieldErrors();
    if (!validateFormOrFocusFirst(e.currentTarget)) return;

    try {
      await resetPassword(otp, newPassword);
      navigate('/login');
    } catch (err) {
      applyApiError(err, formRef.current);
    }
  };

  return (
    <AuthLayout kicker={t('resetPassword.kicker')} heading={t('resetPassword.heading')}>
      <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
        <OtpChallengeBanner
          challenge={resetChallenge}
          onFillDevOtp={(code) => {
            setOtp(code);
            clearFieldError('otp');
          }}
        >
          {t('resetPassword.bannerPrefix')} <strong>{resetChallenge.maskedPhone}</strong>{' '}
          {t('resetPassword.bannerSuffix')}
        </OtpChallengeBanner>

        <TextFormField
          type="text"
          id="reset-otp"
          name="otp"
          label={t('resetPassword.otpLabel')}
          variant="otp"
          value={otp}
          onChange={(e) => {
            setOtp(e.target.value.replace(/\D/g, '').slice(0, 6));
            clearFieldError('otp');
          }}
          inputMode="numeric"
          autoComplete="one-time-code"
          pattern="\d{6}"
          maxLength={6}
          enterKeyHint="next"
          errorId="reset-otp-error"
          errorText={t('validation.otpSixDigits')}
          serverError={fieldErrors.otp}
          serverFieldName="otp"
          required
        />

        <PasswordField
          id="reset-new-password"
          name="new-password"
          label={t('resetPassword.newPasswordLabel')}
          value={newPassword}
          onChange={(val) => {
            setNewPassword(val);
            clearFieldError('newPassword');
          }}
          autoComplete="new-password"
          enterKeyHint="done"
          enforceComplexity
          errorId="reset-password-error"
          errorText={t('validation.newPasswordComplexity')}
          serverError={fieldErrors.newPassword}
          serverFieldName="newPassword"
        />

        <Button type="submit" variant="primary" disabled={loading}>
          {loading ? t('resetPassword.submitting') : t('resetPassword.submit')}
        </Button>

        <CenteredActionLink to="/login" onClick={clearAlerts}>
          {t('resetPassword.cancelLink')}
        </CenteredActionLink>
      </form>
    </AuthLayout>
  );
}
