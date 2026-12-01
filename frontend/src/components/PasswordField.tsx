import { useEffect, useRef, useState } from 'react';
import { useI18n } from '../i18n/I18nContext';
import { syncControlAria } from '../utils/formAria';
import { FieldGroup, LineInput } from './FormField';

interface PasswordFieldProps {
  id: string;
  name: string;
  label: string;
  value: string;
  onChange: (val: string) => void;
  autoComplete: 'current-password' | 'new-password';
  enterKeyHint?: 'next' | 'done';
  enforceComplexity?: boolean;
  errorId: string;
  errorText: string;
  serverError?: string;
  serverFieldName?: string;
}

export function PasswordField({
  id,
  name,
  label,
  value,
  onChange,
  autoComplete,
  enterKeyHint = 'done',
  enforceComplexity = false,
  errorId,
  errorText,
  serverError,
  serverFieldName,
}: PasswordFieldProps) {
  const { t } = useI18n();
  const [visible, setVisible] = useState(false);
  const inputRef = useRef<HTMLInputElement | null>(null);
  const rulesId = `${id}-rules`;

  useEffect(() => {
    syncControlAria(inputRef.current);
  }, [serverError]);

  return (
    <FieldGroup
      id={id}
      label={label}
      required
      errorId={errorId}
      errorText={errorText}
      serverError={serverError}
      beforeInput={
        enforceComplexity && (
          <ul
            id={rulesId}
            className="mb-2 list-disc pl-[18px] text-[0.78rem] leading-[1.45] text-secondary group-field-invalid:font-semibold group-field-invalid:text-error group-field-valid:invisible"
          >
            <li>{t('passwordField.ruleLength')}</li>
            <li>{t('passwordField.ruleCase')}</li>
            <li>{t('passwordField.ruleNumberSpecial')}</li>
          </ul>
        )
      }
    >
      <div className="relative flex items-center">
        <LineInput
          ref={inputRef}
          type={visible ? 'text' : 'password'}
          id={id}
          name={name}
          value={value}
          onChange={(e) => onChange(e.target.value)}
          autoComplete={autoComplete}
          enterKeyHint={enterKeyHint}
          required
          minLength={enforceComplexity ? 8 : 1}
          maxLength={enforceComplexity ? 128 : undefined}
          pattern={enforceComplexity ? '(?=.*\\d)(?=.*[a-z])(?=.*[A-Z])(?=.*[\\W_]).{8,128}' : undefined}
          aria-describedby={enforceComplexity ? rulesId : undefined}
          data-error={errorId}
          data-field={serverFieldName}
          data-server-invalid={serverError ? 'true' : undefined}
        />

        <button
          type="button"
          className="absolute right-0.5 top-1/2 inline-flex -translate-y-1/2 cursor-pointer items-center justify-center rounded-md border-0 bg-transparent p-1.5 text-heading transition-colors hover:bg-[#f2f2f2] focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2"
          aria-label={visible ? t('passwordField.hidePassword') : t('passwordField.showPassword')}
          aria-pressed={visible}
          onClick={() => setVisible((prev) => !prev)}
        >
          {visible ? (
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true">
              <path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94" />
              <path d="M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19" />
              <line x1="1" y1="1" x2="23" y2="23" />
            </svg>
          ) : (
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true">
              <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z" />
              <circle cx="12" cy="12" r="3" />
            </svg>
          )}
        </button>
      </div>
    </FieldGroup>
  );
}
