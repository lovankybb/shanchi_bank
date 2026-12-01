import { useEffect, useRef, type ComponentPropsWithRef, type ReactNode, type Ref } from 'react';
import { syncControlAria } from '../utils/formAria';

export const VN_PHONE_REGEX = '\\s*(?:\\+84|0)[\\s.\\-]*[35789](?:[\\s.\\-]*[0-9]){8}\\s*';

export type LineInputVariant = 'default' | 'otp';

const INPUT_VARIANT_CLASSES: Record<LineInputVariant, string> = {
  default: 'pt-2.5 pr-9 pb-2.5 pl-0.5 text-base font-sans',
  otp: 'min-h-12 pt-2.5 pr-0.5 pb-2.5 pl-0.5 font-mono text-[1.35rem] tracking-[0.38em] text-center',
};

const INPUT_BASE_CLASSES =
  'w-full rounded-none border-0 border-b-[1.5px] border-b-subtle bg-transparent text-ink transition-[border-color,background-color] duration-180 ease-in-out focus:border-b-ink focus:outline-none field-invalid:border-b-error field-invalid:bg-error/[0.04] field-valid:border-b-success';

export function mergeInputRefs<T>(externalRef: Ref<T> | undefined, localRef: { current: T | null }) {
  return (node: T | null) => {
    localRef.current = node;
    if (typeof externalRef === 'function') {
      externalRef(node);
    } else if (externalRef && typeof externalRef === 'object') {
      (externalRef as { current: T | null }).current = node;
    }
  };
}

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
 * Validation message revealed only when an input inside the field group is :user-invalid or has a server field error.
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
  required?: boolean;
  hint?: string;
  hintId?: string;
  beforeInput?: ReactNode;
  errorId: string;
  errorText: string;
  serverError?: string;
  children: ReactNode;
}

/**
 * Accessible form field wrapper pairing label, optional hint/rules, control slot, and deferred/server error message.
 */
export function FieldGroup({
  id,
  label,
  required = false,
  hint,
  hintId,
  beforeInput,
  errorId,
  errorText,
  serverError,
  children,
}: FieldGroupProps) {
  return (
    <div className="group flex flex-col">
      <label htmlFor={id} className="mb-1 text-sm font-medium text-muted">
        {label}
        {required && (
          <span className="ml-0.5 text-error" aria-hidden="true">
            *
          </span>
        )}
      </label>
      {hint && (
        <p id={hintId} className="mb-1.5 text-[0.78rem] text-secondary">
          {hint}
        </p>
      )}
      {beforeInput}
      {children}
      <FieldError id={errorId} message={serverError || errorText} />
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
  serverError?: string;
  serverFieldName?: string;
}

/**
 * Complete labeled line-input field wired with accessible client & server validation tracking.
 */
export function TextFormField({
  id,
  label,
  hint,
  hintId,
  errorId,
  errorText,
  serverError,
  serverFieldName,
  variant = 'default',
  ref,
  ...inputProps
}: TextFormFieldProps) {
  const localRef = useRef<HTMLInputElement | null>(null);
  const describedBy = inputProps['aria-describedby'] ?? (hint ? hintId : undefined);

  useEffect(() => {
    syncControlAria(localRef.current);
  }, [serverError]);

  return (
    <FieldGroup
      id={id}
      label={label}
      required={Boolean(inputProps.required)}
      hint={hint}
      hintId={hintId}
      errorId={errorId}
      errorText={errorText}
      serverError={serverError}
    >
      <LineInput
        ref={mergeInputRefs(ref, localRef)}
        id={id}
        variant={variant}
        aria-describedby={describedBy}
        data-error={errorId}
        data-field={serverFieldName}
        data-server-invalid={serverError ? 'true' : undefined}
        {...inputProps}
      />
    </FieldGroup>
  );
}
