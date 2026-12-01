import { useCallback, useState } from 'react';
import { ApiError } from '../api/authApi';
import { focusFirstServerErrorField } from '../utils/formAria';

/**
 * Tracks backend validation fieldErrors, binds them to inputs, and clears each error on user edit.
 */
export function useFormServerErrors() {
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const clearFieldError = useCallback((field: string) => {
    setFieldErrors((prev) => {
      if (!(field in prev)) return prev;
      const next = { ...prev };
      delete next[field];
      return next;
    });
  }, []);

  const clearAllFieldErrors = useCallback(() => {
    setFieldErrors((prev) => (Object.keys(prev).length === 0 ? prev : {}));
  }, []);

  const applyApiError = useCallback((err: unknown, form: HTMLFormElement | null) => {
    if (err instanceof ApiError && err.fieldErrors && Object.keys(err.fieldErrors).length > 0) {
      setFieldErrors(err.fieldErrors);
      focusFirstServerErrorField(form, err.fieldErrors);
      return;
    }
    clearAllFieldErrors();
  }, [clearAllFieldErrors]);

  return {
    fieldErrors,
    applyApiError,
    clearFieldError,
    clearAllFieldErrors,
  };
}
