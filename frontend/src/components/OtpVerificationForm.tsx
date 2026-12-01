import { useEffect, useRef, useState } from 'react';
import { useFormServerErrors } from '../hooks/useFormServerErrors';
import { useI18n } from '../i18n/I18nContext';
import type { OtpChallenge } from '../types/auth';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';
import { TextFormField } from './FormField';
import { OtpChallengeBanner } from './OtpChallengeBanner';
import { Button } from './ui';

interface OtpVerificationFormProps {
  challenge: OtpChallenge;
  description: string;
  loading: boolean;
  onVerify: (otp: string) => Promise<void>;
  onResend: () => Promise<void>;
  onBack: () => void;
}

export function OtpVerificationForm({
  challenge,
  description,
  loading,
  onVerify,
  onResend,
  onBack,
}: OtpVerificationFormProps) {
  const { t } = useI18n();
  const { fieldErrors, applyApiError, clearFieldError, clearAllFieldErrors } = useFormServerErrors();
  const [otp, setOtp] = useState('');
  const formRef = useRef<HTMLFormElement | null>(null);
  const otpInputRef = useRef<HTMLInputElement | null>(null);
  const otpAbortRef = useRef<AbortController | null>(null);

  useEffect(() => {
    if (!formRef.current) return;
    return attachAccessibleValidation(formRef.current);
  }, []);

  const stopSmsOtpListener = () => {
    if (otpAbortRef.current) {
      otpAbortRef.current.abort();
      otpAbortRef.current = null;
    }
  };

  const startSmsOtpListener = async () => {
    if (!('OTPCredential' in window)) return;
    stopSmsOtpListener();
    const ac = new AbortController();
    otpAbortRef.current = ac;
    try {
      const cred = await (navigator.credentials as unknown as {
        get: (opts: { otp: { transport: string[] }; signal: AbortSignal }) => Promise<{ code?: string } | null>;
      }).get({
        otp: { transport: ['sms'] },
        signal: ac.signal,
      });
      if (cred?.code) {
        setOtp(cred.code);
        window.setTimeout(() => formRef.current?.requestSubmit(), 0);
      }
    } catch (err) {
      if (err instanceof Error && err.name === 'AbortError') return;
    }
  };

  useEffect(() => {
    startSmsOtpListener();
    otpInputRef.current?.focus();
    return () => stopSmsOtpListener();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [challenge.challengeId]);

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    stopSmsOtpListener();
    e.preventDefault();
    clearAllFieldErrors();
    if (!validateFormOrFocusFirst(e.currentTarget)) return;
    try {
      await onVerify(otp.trim());
    } catch (err) {
      applyApiError(err, formRef.current);
    }
  };

  const handleResendClick = async () => {
    stopSmsOtpListener();
    clearAllFieldErrors();
    await onResend();
  };

  return (
    <form ref={formRef} className="flex flex-col gap-5" method="POST" onSubmit={handleSubmit} noValidate>
      <OtpChallengeBanner
        challenge={challenge}
        onFillDevOtp={(code) => {
          setOtp(code);
          clearFieldError('otp');
        }}
      >
        {description}{' '}
        <strong>{challenge.maskedPhone || t('verifyOtp.defaultPhoneFallback')}</strong>.
      </OtpChallengeBanner>

      <TextFormField
        ref={otpInputRef}
        type="text"
        id="device-otp"
        name="otp"
        label={t('verifyOtp.otpLabel')}
        hint={t('verifyOtp.otpHint', { minutes: Math.floor(challenge.expiresInSeconds / 60) })}
        hintId="device-otp-hint"
        variant="otp"
        inputMode="numeric"
        autoComplete="one-time-code"
        pattern="\d{6}"
        maxLength={6}
        enterKeyHint="done"
        errorId="device-otp-error"
        errorText={t('validation.otpSixDigits')}
        serverError={fieldErrors.otp}
        serverFieldName="otp"
        value={otp}
        onChange={(e) => {
          setOtp(e.target.value.replace(/\D/g, '').slice(0, 6));
          clearFieldError('otp');
        }}
        required
      />

      <Button type="submit" variant="primary" disabled={loading}>
        {loading ? t('verifyOtp.submitting') : t('verifyOtp.submit')}
      </Button>

      <div className="mt-2.5 grid grid-cols-2 gap-2.5">
        <Button variant="secondary" disabled={loading} onClick={handleResendClick}>
          {t('verifyOtp.resend')}
        </Button>
        <Button variant="secondary" disabled={loading} onClick={onBack}>
          {t('common.back')}
        </Button>
      </div>
    </form>
  );
}
