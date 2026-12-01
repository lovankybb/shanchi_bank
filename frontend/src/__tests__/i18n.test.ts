import { describe, expect, it } from 'vitest';
import { en } from '../i18n/en';
import { formatTranslation, translateForLanguage } from '../i18n/I18nContext';
import { vi } from '../i18n/vi';
import { formatDateTime, formatRemainingSeconds, formatVnd } from '../utils/format';

function collectLeafEntries(obj: Record<string, unknown>, prefix = ''): Array<[string, string]> {
  const entries: Array<[string, string]> = [];
  for (const [key, val] of Object.entries(obj)) {
    const path = prefix ? `${prefix}.${key}` : key;
    if (typeof val === 'string') {
      entries.push([path, val]);
    } else if (val && typeof val === 'object') {
      entries.push(...collectLeafEntries(val as Record<string, unknown>, path));
    }
  }
  return entries;
}

function extractPlaceholders(text: string): string[] {
  return [...text.matchAll(/\{(\w+)\}/g)].map((m) => m[1]).sort();
}

describe('frontend i18n dictionaries and formatters', () => {
  it('maintains 1-1 key and placeholder parity between vi and en dictionaries', () => {
    const viEntries = new Map(collectLeafEntries(vi as unknown as Record<string, unknown>));
    const enEntries = new Map(collectLeafEntries(en as unknown as Record<string, unknown>));

    expect([...viEntries.keys()].sort()).toEqual([...enEntries.keys()].sort());

    for (const [key, viVal] of viEntries.entries()) {
      const enVal = enEntries.get(key) ?? '';
      expect(viVal.trim().length, `vi.${key} must not be blank`).toBeGreaterThan(0);
      expect(enVal.trim().length, `en.${key} must not be blank`).toBeGreaterThan(0);
      expect(extractPlaceholders(enVal), `placeholder parity for ${key}`).toEqual(
        extractPlaceholders(viVal),
      );
    }
  });

  it('interpolates translation tokens and formats locale-specific currency/time', () => {
    expect(formatTranslation('Valid for {minutes} min(s)', { minutes: 5 })).toBe('Valid for 5 min(s)');
    expect(translateForLanguage('vi', 'verifyOtp.otpHint', { minutes: 5 })).toContain('5 phút');
    expect(translateForLanguage('en', 'verifyOtp.otpHint', { minutes: 5 })).toContain('5 minutes');

    expect(formatRemainingSeconds(125)).toBe('02:05');
    expect(formatRemainingSeconds(-3)).toBe('00:00');
    expect(formatVnd(100000, 'VND', 'vi')).toContain('100.000');
    expect(formatDateTime(null, 'N/A', 'en')).toBe('N/A');
  });
});
