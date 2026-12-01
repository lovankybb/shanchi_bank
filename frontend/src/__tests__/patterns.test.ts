import { describe, expect, it } from 'vitest';
import { VN_PHONE_REGEX } from '../components/FormField';

const PASSWORD_PATTERN = '(?=.*\\d)(?=.*[a-z])(?=.*[A-Z])(?=.*[\\W_]).{8,128}';

describe('HTML input pattern compatibility under ES2024 /v and /u flags', () => {
  it('compiles VN_PHONE_REGEX in both v (unicodeSets) and u modes and validates Vietnam mobile formats', () => {
    for (const flag of ['v', 'u'] as const) {
      const re = new RegExp(`^(?:${VN_PHONE_REGEX})$`, flag);

      expect(re.test('0912345678')).toBe(true);
      expect(re.test('+84912345678')).toBe(true);
      expect(re.test('+84 987 654 312')).toBe(true);
      expect(re.test('035-123-4567')).toBe(true);
      expect(re.test('098.765.4321')).toBe(true);
      expect(re.test('  0912 345 678  ')).toBe(true);

      expect(re.test('0123456789')).toBe(false);
      expect(re.test('091234567')).toBe(false);
      expect(re.test('09123456789')).toBe(false);
      expect(re.test('+8412345678')).toBe(false);
      expect(re.test('abc')).toBe(false);
    }
  });

  it('compiles password, 6-digit OTP/PIN, and 10-digit account patterns under v and u flags', () => {
    for (const flag of ['v', 'u'] as const) {
      const pwdRe = new RegExp(`^(?:${PASSWORD_PATTERN})$`, flag);
      expect(pwdRe.test('StrongPass!1')).toBe(true);
      expect(pwdRe.test('weak')).toBe(false);
      expect(pwdRe.test('NoSpecial123')).toBe(false);

      const sixDigitsRe = new RegExp('^(?:\\d{6})$', flag);
      expect(sixDigitsRe.test('123456')).toBe(true);
      expect(sixDigitsRe.test('12345')).toBe(false);

      const tenDigitsRe = new RegExp('^(?:\\d{10})$', flag);
      expect(tenDigitsRe.test('8888666699')).toBe(true);
      expect(tenDigitsRe.test('123456')).toBe(false);
      expect(tenDigitsRe.test('ABC1234567')).toBe(false);
    }
  });
});
