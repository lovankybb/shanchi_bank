import type { ComponentPropsWithRef, ReactNode } from 'react';

export const VN_PHONE_REGEX = '^(?:\\+84|0)(3|5|7|8|9)[0-9]{8}$';

export type LineInputVariant = 'default' | 'otp';

const INPUT_VARIANT_CLASSES: Record<LineInputVariant, string> = {
  default: 'pt-2.5 pr-9 pb-2.5 pl-0.5 text-base font-sans',
  otp: 'min-h-12 pt-2.5 pr-0.5 pb-2.5 pl-0.5 font-mono text-[1.35rem] tracking-[0.38em] text-center',
};

const INPUT_BASE_CLASSES =
  'w-full rounded-none border-0 border-b-[1.5px] border-b-subtle bg-transparent text-ink transition-[border-color,background-color] duration-180 ease-in-out focus:border-b-ink focus:outline-none field-invalid:border-b-error field-invalid:bg-error/[0.04] field-valid:border-b-success';

interface LineInputProps extends ComponentPropsWithRef<'input'> {
  variant?: LineInputVariant;
}

/**
 * Bottom-bordered line input supporting standard text and spaced OTP variants.
 */
export function LineInput({ variant = 'default', className = '', ref, ...props }: LineInputProps) {
  return (
    <input
      ref={ref}
      className={`${INPUT_BASE_CLASSES} ${INPUT_VARIANT_CLASSES[variant]} ${className}`.trim()}
      {...props}
    />
  );
}

/**
 * Validation message revealed only when an input inside the field group is :user-invalid.
 */
export function FieldError({ id, message }: { id: string; message: string }) {
  return (
    <div id={id} className="mt-1.5 hidden text-[0.8rem] leading-[1.35] text-error group-field-invalid:block">
      <span role="img" aria-label="Error">
        ❌
      </span>{' '}
      {message}
    </div>
  );
}

interface FieldGroupProps {
  id: string;
  label: string;
  hint?: string;
  hintId?: string;
  beforeInput?: ReactNode;
  errorId: string;
  errorText: string;
  children: ReactNode;
}

/**
 * Accessible form field wrapper pairing label, optional hint/rules, control slot, and deferred error message.
 */
export function FieldGroup({
  id,
  label,
  hint,
  hintId,
  beforeInput,
  errorId,
  errorText,
  children,
}: FieldGroupProps) {
  return (
    <div className="group flex flex-col">
      <label htmlFor={id} className="mb-1 text-sm font-medium text-muted">
        {label}
      </label>
      {hint && (
        <p id={hintId} className="mb-1.5 text-[0.78rem] text-secondary">
          {hint}
        </p>
      )}
      {beforeInput}
      {children}
      <FieldError id={errorId} message={errorText} />
    </div>
  );
}

interface TextFormFieldProps extends Omit<LineInputProps, 'id'> {
  id: string;
  label: string;
  hint?: string;
  hintId?: string;
  errorId: string;
  errorText: string;
}

/**
 * Complete labeled line-input field wired with accessible error tracking.
 */
export function TextFormField({
  id,
  label,
  hint,
  hintId,
  errorId,
  errorText,
  variant = 'default',
  ref,
  ...inputProps
}: TextFormFieldProps) {
  const describedBy = inputProps['aria-describedby'] ?? (hint ? hintId : undefined);

  return (
    <FieldGroup id={id} label={label} hint={hint} hintId={hintId} errorId={errorId} errorText={errorText}>
      <LineInput
        ref={ref}
        id={id}
        variant={variant}
        aria-describedby={describedBy}
        data-error={errorId}
        {...inputProps}
      />
    </FieldGroup>
  );
}
