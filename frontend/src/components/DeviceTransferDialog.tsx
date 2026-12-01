import { useEffect, useRef, useState } from 'react';
import { TextFormField } from './FormField';
import { AlertBanner, Badge, Button } from './ui';
import { extractApiErrorMessage, useAuth } from '../context/AuthContext';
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
  const {
    session,
    loading,
    activeTransferCode,
    transferCodeRemainingSeconds,
    generateTransferCode,
  } = useAuth();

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
      setPinCode('');
      setCopiedTransferCode(false);
      setShowPinFormOverride(false);
      dialog.showModal();
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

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
    setPinCode('');
    setCopiedTransferCode(false);
    setShowPinFormOverride(false);
    onClose();
  };

  const handleGenerateTransferCode = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setModalError(null);
    if (!validateFormOrFocusFirst(e.currentTarget)) return;

    try {
      const created = await generateTransferCode(pinCode, { silentAlerts: true });
      setPinCode('');
      if (created) {
        setShowPinFormOverride(false);
      }
    } catch (err) {
      setPinCode('');
      setModalError(extractApiErrorMessage(err));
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
              <Badge>Smart OTP PIN</Badge>
              {hasActiveCode && <Badge tone="warning">Mã đang hiệu lực</Badge>}
            </div>
            <h1 id="device-transfer-dialog-title" className="font-serif text-[1.35rem] font-bold leading-snug text-heading">
              {showingPinForm ? 'Lấy mã đổi thiết bị' : 'Mã xác thực chuyển thiết bị'}
            </h1>
          </div>

          <button
            type="button"
            onClick={requestClose}
            aria-label="Đóng hộp thoại"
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
            Đang có yêu cầu chuyển quyền truy cập sang thiết bị{' '}
            <strong>{pendingTransfer.newDeviceName || 'Không xác định'}</strong>.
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
              Nhập mã PIN Smart OTP 6 số của bạn để phát hành mã xác thực 1 lần dùng cho thiết bị mới. Sau khi thiết bị mới xác nhận, thiết bị hiện tại sẽ tự động hủy liên kết.
            </p>

            <TextFormField
              ref={pinInputRef}
              type="password"
              id="transfer-pin"
              name="pinCode"
              label="Mã PIN Smart OTP (6 số)"
              hint="Nhập mã PIN Smart OTP đã tạo khi đăng ký tài khoản."
              hintId="transfer-pin-hint"
              inputMode="numeric"
              autoComplete="off"
              pattern="\d{6}"
              maxLength={6}
              enterKeyHint="done"
              errorId="transfer-pin-error"
              errorText="Mã PIN Smart OTP phải gồm đúng 6 chữ số."
              value={pinCode}
              onChange={(e) => {
                setPinCode(e.target.value.replace(/\D/g, '').slice(0, 6));
                if (modalError) setModalError(null);
              }}
              required
            />

            <div className="mt-1 grid grid-cols-1 gap-2.5 sm:grid-cols-[1fr_auto]">
              <Button type="submit" variant="primary" disabled={loading}>
                {loading ? 'Đang tạo mã...' : 'Xác nhận & Lấy mã'}
              </Button>
              <Button type="button" variant="secondary" className="sm:px-5" disabled={loading} onClick={requestClose}>
                Hủy
              </Button>
            </div>
          </form>
        ) : (
          activeTransferCode && (
            <div className="flex flex-col gap-4">
              <div className="rounded-[12px] border border-dashed border-[#d97706] bg-[#fffbeb] p-5 text-center">
                <div className="text-xs font-semibold uppercase tracking-[0.06em] text-[#92400e]">
                  Mã xác thực chuyển thiết bị
                </div>
                <div className="my-2.5 font-mono text-[2rem] font-bold tracking-[0.35em] text-[#78350f]">
                  {activeTransferCode.code}
                </div>
                <div className="mb-3.5 text-xs text-[#92400e]">
                  Hiệu lực còn: <strong>{formatRemainingSeconds(transferCodeRemainingSeconds)}</strong> • Chỉ dùng 1 lần
                </div>
                <Button
                  ref={copyButtonRef}
                  variant="pill"
                  onClick={() => handleCopyTransferCode(activeTransferCode.code)}
                >
                  {copiedTransferCode ? 'Đã sao chép mã' : 'Sao chép mã'}
                </Button>
              </div>

              <p className="text-[0.82rem] leading-relaxed text-secondary">
                Nhập mã gồm 6 chữ số ở trên vào màn hình <strong>Xác thực thiết bị mới</strong> trên thiết bị{' '}
                <strong>{pendingTransfer?.newDeviceName || 'mới'}</strong> để hoàn tất chuyển giao quyền truy cập.
              </p>

              <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
                <Button
                  type="button"
                  variant="secondary"
                  disabled={loading}
                  onClick={() => {
                    setModalError(null);
                    setPinCode('');
                    setShowPinFormOverride(true);
                  }}
                >
                  Tạo mã khác
                </Button>
                <Button type="button" variant="primary" onClick={requestClose}>
                  Đóng
                </Button>
              </div>
            </div>
          )
        )}
      </div>
    </dialog>
  );
}
