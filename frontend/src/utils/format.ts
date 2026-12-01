import { getStoredLanguage, type Language } from '../i18n/types';

function toIntlLocale(lang: Language): string {
  return lang === 'en' ? 'en-US' : 'vi-VN';
}

/**
 * Formats an amount in Vietnamese Dong (or given currency code) using the active display locale.
 */
export function formatVnd(amount: number, currency: string, lang: Language = getStoredLanguage()): string {
  return new Intl.NumberFormat(toIntlLocale(lang), {
    style: 'currency',
    currency: currency || 'VND',
  }).format(amount);
}

/**
 * Formats an ISO timestamp into short localized date and time, returning a fallback if invalid.
 */
export function formatDateTime(
  iso?: string | null,
  fallback = '—',
  lang: Language = getStoredLanguage(),
): string {
  if (!iso) return fallback;
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return fallback;
  return new Intl.DateTimeFormat(toIntlLocale(lang), {
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(d);
}

/**
 * Formats remaining seconds as MM:SS for countdown displays.
 */
export function formatRemainingSeconds(totalSeconds: number): string {
  const safe = Math.max(0, totalSeconds);
  const mins = Math.floor(safe / 60);
  const secs = safe % 60;
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}
