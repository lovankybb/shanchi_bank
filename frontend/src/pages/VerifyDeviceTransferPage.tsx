import { useEffect, useRef, useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';
import { TextFormField } from '../components/FormField';
import { AlertBanner, Button } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { useFormServerErrors } from '../hooks/useFormServerErrors';
import { useDocumentTitle, useI18n } from '../i18n/I18nContext';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';

export function VerifyDeviceTransferPage() {
  const navigate = useNavigate();
  const { t } = useI18n();
  useDocumentTitle(t('verifyDeviceTransfer.pageTitle'));

  const {
    pendingDeviceTransfer,
    loading,
    verifyPendingDeviceTransfer,
    cancelPendingDeviceTransfer,
  } = useAuth();

  const { fieldErrors, applyApiError, clearFieldError, clearAllFieldErrors } = useFormServerErrors();
  const [transferCode, setTransferCode] = useState('');
  const formRef = useRef<HTMLFormElement | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (!formRef.current) return;
    return attachAccessibleValidation(formRef.current);
  }, []);

  useEffect(() => {
    inputRef.current?.focus();
  }, [pendingDeviceTransfer?.transferChallengeId]);

  if (!pendingDeviceTransfer) {
    return <Navigate to="/login" replace />;
  }

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    clearAllFieldErrors();
    if (!validateFormOrFocusFirst(e.currentTarget)) return;

    try {
      await verifyPendingDeviceTransfer(transferCode);
      navigate('/dashboard');
    } catch (err) {
      applyApiError(err, formRef.current);
    }
  };

  const handleCancel = async () => {
    await cancelPendingDeviceTransfer();
    navigate('/login');
  };

  return (
    <AuthLayout kicker={t('verifyDeviceTransfer.kicker')} heading={t('verifyDeviceTransfer.heading')} showDeviceBar={false}>
      <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
        <AlertBanner variant="info">
          <h2 className="mb-1 text-sm font-bold text-heading">
            {t('verifyDeviceTransfer.alertTitle')}
          </h2>
          <p className="text-[0.84rem] text-secondary">
            {t('verifyDeviceTransfer.alertStep1')}{' '}
            <strong className="text-heading">{pendingDeviceTransfer.currentDeviceName || t('common.unknownDevice')}</strong>
            {t('verifyDeviceTransfer.alertStep2')}{' '}
            <strong className="text-heading">{t('verifyDeviceTransfer.alertMenu')}</strong> →{' '}
            {t('verifyDeviceTransfer.alertStep3')}{' '}
            <strong className="text-heading">{t('verifyDeviceTransfer.alertAction')}</strong>{' '}
            {t('verifyDeviceTransfer.alertStep4')}{' '}
            <strong className="text-heading">{t('verifyDeviceTransfer.alertPin')}</strong>{' '}
            {t('verifyDeviceTransfer.alertStep5')}{' '}
            <strong className="text-heading">{pendingDeviceTransfer.newDeviceName || t('common.unknownDevice')}</strong>.
          </p>
        </AlertBanner>

        <TextFormField
          ref={inputRef}
          type="text"
          id="transfer-code"
          name="transferCode"
          label={t('verifyDeviceTransfer.codeLabel')}
          hint={t('verifyDeviceTransfer.codeHint', {
            minutes: Math.floor(pendingDeviceTransfer.expiresInSeconds / 60),
          })}
          hintId="transfer-code-hint"
          variant="otp"
          inputMode="numeric"
          autoComplete="one-time-code"
          pattern="\d{6}"
          maxLength={6}
          enterKeyHint="done"
          errorId="transfer-code-error"
          errorText={t('validation.transferCodeSixDigits')}
          serverError={fieldErrors.transferCode}
          serverFieldName="transferCode"
          value={transferCode}
          onChange={(e) => {
            setTransferCode(e.target.value.replace(/\D/g, '').slice(0, 6));
            clearFieldError('transferCode');
          }}
          required
        />

        <Button type="submit" variant="primary" disabled={loading}>
          {loading ? t('verifyDeviceTransfer.submitting') : t('verifyDeviceTransfer.submit')}
        </Button>

        <Button type="button" variant="secondary" disabled={loading} onClick={handleCancel}>
          {t('verifyDeviceTransfer.cancelButton')}
        </Button>
      </form>
    </AuthLayout>
  );
}
