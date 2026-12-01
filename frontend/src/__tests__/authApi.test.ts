import { describe, expect, it, vi } from 'vitest';
import { ApiError, logoutSession } from '../api/authApi';
import { extractApiErrorMessage } from '../context/AuthContext';
import { LANGUAGE_STORAGE_KEY } from '../i18n/types';

describe('authApi and extractApiErrorMessage', () => {
  it('sends Accept-Language header matching active stored language', async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'en');
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ message: 'Signed out successfully.' }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    );

    const res = await logoutSession('ref-123');
    expect(res.message).toBe('Signed out successfully.');
    expect(fetchSpy).toHaveBeenCalledTimes(1);

    const [, init] = fetchSpy.mock.calls[0];
    expect((init?.headers as Record<string, string>)['Accept-Language']).toBe('en');
  });

  it('safely handles non-JSON gateway errors without crashing JSON.parse', async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'en');
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response('<html>502 Bad Gateway</html>', {
        status: 502,
        headers: { 'Content-Type': 'text/html' },
      }),
    );

    await expect(logoutSession('ref-123')).rejects.toMatchObject({
      status: 502,
      errorCode: 'REQUEST_FAILED',
      message: 'Unable to process your request (502). Please try again.',
    });
  });

  it('extracts hidden-field validation errors directly and falls back to summary for visible fields', () => {
    const visibleErr = new ApiError(400, 'VALIDATION_ERROR', 'Thông tin cung cấp chưa hợp lệ.', {
      phoneNumber: 'Số điện thoại không hợp lệ',
      accountNumber: 'Số tài khoản phải gồm 10 chữ số',
    });
    expect(extractApiErrorMessage(visibleErr, 'vi')).toBe('Thông tin cung cấp chưa hợp lệ.');

    const hiddenErr = new ApiError(400, 'VALIDATION_ERROR', 'Thông tin cung cấp chưa hợp lệ.', {
      deviceId: 'Không thể nhận diện thiết bị đang sử dụng.',
      phoneNumber: 'Số điện thoại không hợp lệ',
    });
    expect(extractApiErrorMessage(hiddenErr, 'vi')).toBe('Không thể nhận diện thiết bị đang sử dụng.');

    expect(extractApiErrorMessage(new TypeError('Failed to fetch'), 'en')).toContain(
      'Unable to connect to our banking service',
    );
  });
});
