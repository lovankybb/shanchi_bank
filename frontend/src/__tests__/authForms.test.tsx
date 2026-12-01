import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../context/AuthContext';
import { I18nProvider } from '../i18n/I18nContext';
import { LoginPage } from '../pages/LoginPage';
import { RegisterPage } from '../pages/RegisterPage';

function renderWithProviders(ui: React.ReactElement) {
  return render(
    <MemoryRouter>
      <I18nProvider>
        <AuthProvider>{ui}</AuthProvider>
      </I18nProvider>
    </MemoryRouter>,
  );
}

describe('Auth forms integration (i18n, 10-digit accountNumber, and inline fieldErrors)', () => {
  it('switches language between VI and EN and updates document lang and labels', async () => {
    renderWithProviders(<LoginPage />);

    expect(document.documentElement.lang).toBe('vi');
    expect(screen.getByRole('heading', { name: 'ĐĂNG NHẬP' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'EN' }));

    await waitFor(() => {
      expect(document.documentElement.lang).toBe('en');
    });
    expect(screen.getByRole('heading', { name: 'SIGN IN' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeInTheDocument();
  });

  it('enforces 10 numeric digits on desired accountNumber, binds inline server fieldErrors, and clears on edit', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(
        JSON.stringify({
          status: 400,
          errorCode: 'VALIDATION_ERROR',
          message: 'Thông tin cung cấp chưa hợp lệ. Quý khách vui lòng kiểm tra lại.',
          fieldErrors: {
            accountNumber: 'Số tài khoản mong muốn phải gồm đúng 10 chữ số.',
          },
        }),
        { status: 400, headers: { 'Content-Type': 'application/json' } },
      ),
    );

    renderWithProviders(<RegisterPage />);

    const fullNameInput = screen.getByLabelText(/Họ và tên/i) as HTMLInputElement;
    const phoneInput = screen.getByLabelText(/Số điện thoại/i) as HTMLInputElement;
    const passwordInput = screen.getByLabelText(/^Mật khẩu/i) as HTMLInputElement;
    const pinInput = screen.getByLabelText(/Mã PIN Smart OTP/i) as HTMLInputElement;
    const accountInput = screen.getByLabelText(/Số tài khoản mong muốn/i) as HTMLInputElement;

    fireEvent.change(fullNameInput, { target: { value: 'Nguyen Van A' } });
    fireEvent.change(phoneInput, { target: { value: '0912 345 678' } });
    fireEvent.change(passwordInput, { target: { value: 'StrongPass!1' } });
    fireEvent.change(pinInput, { target: { value: '123456' } });

    // Non-digits are stripped and length capped at 10
    fireEvent.change(accountInput, { target: { value: 'abc123456789012' } });
    expect(accountInput.value).toBe('1234567890');

    fireEvent.submit(accountInput.closest('form')!);

    await waitFor(() => {
      expect(fetchSpy).toHaveBeenCalledTimes(1);
    });

    await waitFor(() => {
      expect(accountInput).toHaveAttribute('aria-invalid', 'true');
      expect(screen.getByText('Số tài khoản mong muốn phải gồm đúng 10 chữ số.')).toBeInTheDocument();
    });

    // Editing the field clears the server error immediately
    fireEvent.change(accountInput, { target: { value: '8888666699' } });
    await waitFor(() => {
      expect(accountInput).not.toHaveAttribute('data-server-invalid');
      expect(accountInput).toHaveAttribute('aria-invalid', 'false');
    });
  });

  it('displays server fieldErrors inline on LoginPage when backend rejects login payload', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(
        JSON.stringify({
          status: 400,
          errorCode: 'VALIDATION_ERROR',
          message: 'Thông tin cung cấp chưa hợp lệ.',
          fieldErrors: {
            phoneNumber: 'Số điện thoại chưa đúng định dạng tại Việt Nam.',
          },
        }),
        { status: 400, headers: { 'Content-Type': 'application/json' } },
      ),
    );

    renderWithProviders(<LoginPage />);

    const phoneInput = screen.getByLabelText(/Số điện thoại/i) as HTMLInputElement;
    const passwordInput = screen.getByLabelText(/^Mật khẩu/i) as HTMLInputElement;

    fireEvent.change(phoneInput, { target: { value: '0912345678' } });
    fireEvent.change(passwordInput, { target: { value: 'StrongPass!1' } });
    fireEvent.submit(phoneInput.closest('form')!);

    await waitFor(() => {
      expect(phoneInput).toHaveAttribute('aria-invalid', 'true');
      expect(screen.getByText('Số điện thoại chưa đúng định dạng tại Việt Nam.')).toBeInTheDocument();
    });
  });
});
