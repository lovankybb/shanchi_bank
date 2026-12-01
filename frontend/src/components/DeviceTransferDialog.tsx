import { useEffect, useRef, useState } from 'react';
import { TextFormField } from './FormField';
import { AlertBanner, Badge, Button } from './ui';
import { extractApiErrorMessage, useAuth } from '../context/AuthContext';
import { useFormServerErrors } from '../hooks/useFormServerErrors';
import { useI18n } from '../i18n/I18nContext';
import { attachAccessibleValidation, validateFormOrFocusFirst } from '../utils/formAria';
import { formatRemainingSeconds } from '../utils/format';

interface DeviceTransferDialogProps {
  open: boolean;
  onClose: () => void;
}

/**
 * Accessible native modal dialog for verifying Smart OTP PIN and issuing a one-time device transfer code.
 */
export function DeviceTransferDialog({ open, onClose }: DeviceTransferDialogProps) {
  const { lang, t } = useI18n();
  const {
    session,
    loading,
    activeTransferCode,
    transferCodeRemainingSeconds,
    generateTransferCode,
  } = useAuth();

  const { fieldErrors, applyApiError, clearFieldError, clearAllFieldErrors } = useFormServerErrors();
  const [pinCode, setPinCode] = useState('');
  const [modalError, setModalError] = useState<string | null>(null);
  const [copiedTransferCode, setCopiedTransferCode] = useState(false);
  const [showPinFormOverride, setShowPinFormOverride] = useState(false);

  const dialogRef = useRef<HTMLDialogElement | null>(null);
  const pinFormRef = useRef<HTMLFormElement | null>(null);
  const pinInputRef = useRef<HTMLInputElement | null>(null);
  const copyButtonRef = useRef<HTMLButtonElement | null>(null);

  const hasActiveCode = Boolean(activeTransferCode) && transferCodeRemainingSeconds > 0;
  const showingPinForm = !hasActiveCode || showPinFormOverride;
  const pendingTransfer = session?.pendingTransfer;

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;

    if (open && !dialog.open) {
      setModalError(null);
      clearAllFieldErrors();
      setPinCode('');
      setCopiedTransferCode(false);
      setShowPinFormOverride(false);
      dialog.showModal();
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [clearAllFieldErrors, open]);

  useEffect(() => {
    if (!open) return;
    const raf = window.requestAnimationFrame(() => {
      if (showingPinForm) {
        pinFormRef.current?.reset();
        pinInputRef.current?.focus();
      } else {
        copyButtonRef.current?.focus();
      }
    });
    return () => window.cancelAnimationFrame(raf);
  }, [open, showingPinForm]);

  useEffect(() => {
    if (!open || !showingPinForm || !pinFormRef.current) return;
    return attachAccessibleValidation(pinFormRef.current);
  }, [open, showingPinForm]);

  const requestClose = () => {
    const dialog = dialogRef.current;
    if (dialog?.open) {
      dialog.close();
    } else {
      onClose();
    }
  };

  const handleNativeClose = () => {
    if (dialogRef.current) {
      dialogRef.current.returnValue = '';
    }
    setModalError(null);
    clearAllFieldErrors();
    setPinCode('');
    setCopiedTransferCode(false);
    setShowPinFormOverride(false);
    onClose();
  };

  const handleGenerateTransferCode = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setModalError(null);
    clearAllFieldErrors();
    if (!validateFormOrFocusFirst(e.currentTarget)) return;

    try {
      const created = await generateTransferCode(pinCode, { silentAlerts: true });
      setPinCode('');
      if (created) {
        setShowPinFormOverride(false);
      }
    } catch (err) {
      setPinCode('');
      applyApiError(err, pinFormRef.current);
      setModalError(extractApiErrorMessage(err, lang));
      window.requestAnimationFrame(() => pinInputRef.current?.focus());
    }
  };

  const handleCopyTransferCode = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code);
      setCopiedTransferCode(true);
      window.setTimeout(() => setCopiedTransferCode(false), 2000);
    } catch {
      // Clipboard API unavailable
    }
  };

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby="device-transfer-dialog-title"
      onClose={handleNativeClose}
      className="m-auto max-h-[calc(100dvh-2rem)] w-[min(100%-2rem,480px)] overflow-y-auto rounded-[16px] border border-[#e5e5e5] bg-surface p-0 text-ink shadow-frame"
    >
      <div className="flex flex-col gap-5 p-6">
        <div className="flex items-start justify-between gap-4 border-b border-[#efefef] pb-4">
          <div className="flex flex-col gap-1.5">
            <div className="flex items-center gap-2">
              <Badge>{t('transferDialog.badgePin')}</Badge>
              {hasActiveCode && <Badge tone="warning">{t('transferDialog.badgeActive')}</Badge>}
            </div>
            <h1 id="device-transfer-dialog-title" className="font-serif text-[1.35rem] font-bold leading-snug text-heading">
              {showingPinForm ? t('transferDialog.titlePinForm') : t('transferDialog.titleCodeView')}
            </h1>
          </div>

          <button
            type="button"
            onClick={requestClose}
            aria-label={t('transferDialog.closeLabel')}
            className="inline-flex h-9 w-9 shrink-0 cursor-pointer items-center justify-center rounded-lg border border-transparent text-secondary transition-colors hover:bg-[#f2f2f2] hover:text-ink focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2"
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
              <line x1="18" y1="6" x2="6" y2="18" />
              <line x1="6" y1="6" x2="18" y2="18" />
            </svg>
          </button>
        </div>

        {pendingTransfer && (
          <AlertBanner variant="info" className="mb-0">
            {t('transferDialog.pendingTransferPrefix')}{' '}
            <strong>{pendingTransfer.newDeviceName || t('common.unknownDevice')}</strong>.
          </AlertBanner>
        )}

        {modalError && (
          <AlertBanner variant="error" role="alert" className="mb-0">
            {modalError}
          </AlertBanner>
        )}

        {showingPinForm ? (
          <form
            ref={pinFormRef}
            className="flex flex-col gap-4"
            method="POST"
            onSubmit={handleGenerateTransferCode}
            noValidate
          >
            <p className="text-[0.84rem] leading-relaxed text-secondary">
              {t('transferDialog.pinInstructions')}
            </p>

            <TextFormField
              ref={pinInputRef}
              type="password"
              id="transfer-pin"
              name="pinCode"
              label={t('transferDialog.pinLabel')}
              hint={t('transferDialog.pinHint')}
              hintId="transfer-pin-hint"
              inputMode="numeric"
              autoComplete="off"
              pattern="\d{6}"
              maxLength={6}
              enterKeyHint="done"
              errorId="transfer-pin-error"
              errorText={t('validation.pinSixDigits')}
              serverError={fieldErrors.pinCode}
              serverFieldName="pinCode"
              value={pinCode}
              onChange={(e) => {
                setPinCode(e.target.value.replace(/\D/g, '').slice(0, 6));
                clearFieldError('pinCode');
                if (modalError) setModalError(null);
              }}
              required
            />

            <div className="mt-1 grid grid-cols-1 gap-2.5 sm:grid-cols-[1fr_auto]">
              <Button type="submit" variant="primary" disabled={loading}>
                {loading ? t('transferDialog.issuing') : t('transferDialog.confirmAndIssue')}
              </Button>
              <Button type="button" variant="secondary" className="sm:px-5" disabled={loading} onClick={requestClose}>
                {t('common.cancel')}
              </Button>
            </div>
          </form>
        ) : (
          activeTransferCode && (
            <div className="flex flex-col gap-4">
              <div className="rounded-[12px] border border-dashed border-[#d97706] bg-[#fffbeb] p-5 text-center">
                <div className="text-xs font-semibold uppercase tracking-[0.06em] text-[#92400e]">
                  {t('transferDialog.codeBoxHeading')}
                </div>
                <div className="my-2.5 font-mono text-[2rem] font-bold tracking-[0.35em] text-[#78350f]">
                  {activeTransferCode.code}
                </div>
                <div className="mb-3.5 text-xs text-[#92400e]">
                  {t('transferDialog.remainingValidity')}{' '}
                  <strong>{formatRemainingSeconds(transferCodeRemainingSeconds)}</strong> •{' '}
                  {t('transferDialog.oneTimeOnly')}
                </div>
                <Button
                  ref={copyButtonRef}
                  variant="pill"
                  onClick={() => handleCopyTransferCode(activeTransferCode.code)}
                >
                  {copiedTransferCode ? t('transferDialog.copiedCode') : t('transferDialog.copyCode')}
                </Button>
              </div>

              <p className="text-[0.82rem] leading-relaxed text-secondary">
                {t('transferDialog.instructionsBefore')} <strong>{t('transferDialog.instructionsScreen')}</strong>{' '}
                {t('transferDialog.instructionsMiddle')}{' '}
                <strong>{pendingTransfer?.newDeviceName || t('transferDialog.instructionsDeviceFallback')}</strong>{' '}
                {t('transferDialog.instructionsAfter')}
              </p>

              <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
                <Button
                  type="button"
                  variant="secondary"
                  disabled={loading}
                  onClick={() => {
                    setModalError(null);
                    clearAllFieldErrors();
                    setPinCode('');
                    setShowPinFormOverride(true);
                  }}
                >
                  {t('transferDialog.generateAnother')}
                </Button>
                <Button type="button" variant="primary" onClick={requestClose}>
                  {t('common.close')}
                </Button>
              </div>
            </div>
          )
        )}
      </div>
    </dialog>
  );
}
