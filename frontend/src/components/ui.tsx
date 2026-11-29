import type { ButtonHTMLAttributes, ReactNode } from 'react';
import { Link, type LinkProps } from 'react-router-dom';

export type BannerVariant = 'error' | 'success' | 'info';

const BANNER_VARIANTS: Record<BannerVariant, string> = {
  error: 'bg-error-bg text-error-text border-error-border',
  success: 'bg-success-bg text-success-text border-success-border',
  info: 'bg-[#f3f4f6] text-ink border-[#e5e7eb]',
};

interface AlertBannerProps {
  variant?: BannerVariant;
  role?: 'alert' | 'status';
  className?: string;
  children: ReactNode;
}

/**
 * Reusable status banner styled consistently for error, success, and info states.
 */
export function AlertBanner({ variant = 'info', role, className = '', children }: AlertBannerProps) {
  return (
    <div
      role={role}
      className={`mb-4 rounded-lg border px-3.5 py-3 text-sm leading-[1.45] ${BANNER_VARIANTS[variant]} ${className}`.trim()}
    >
      {children}
    </div>
  );
}

interface AuthAlertsProps {
  errorBanner: string | null;
  successBanner: string | null;
}

/**
 * Displays active error and success banners from AuthContext.
 */
export function AuthAlerts({ errorBanner, successBanner }: AuthAlertsProps) {
  return (
    <>
      {errorBanner && (
        <AlertBanner variant="error" role="alert">
          {errorBanner}
        </AlertBanner>
      )}
      {successBanner && (
        <AlertBanner variant="success" role="status">
          {successBanner}
        </AlertBanner>
      )}
    </>
  );
}

export type ButtonVariant = 'primary' | 'secondary' | 'pill' | 'outline';

const BUTTON_VARIANTS: Record<ButtonVariant, string> = {
  primary:
    'w-full min-h-12 border-0 rounded-lg bg-ink text-white font-sans text-base font-semibold cursor-pointer shadow-primary transition-[transform,background-color,opacity] duration-150 ease-in-out hover:not-disabled:bg-ink-hover active:not-disabled:translate-y-px disabled:opacity-60 disabled:cursor-not-allowed focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2',
  secondary:
    'w-full min-h-[42px] border border-subtle rounded-lg bg-surface text-heading font-sans text-[0.9rem] font-semibold cursor-pointer transition-colors hover:not-disabled:bg-[#f6f6f6] disabled:opacity-60 disabled:cursor-not-allowed focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2',
  pill:
    'border border-rule bg-surface text-heading rounded-md px-[9px] py-1 text-[0.74rem] font-semibold cursor-pointer whitespace-nowrap transition-colors hover:not-disabled:bg-[#f5f5f5] disabled:opacity-60 disabled:cursor-not-allowed focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2',
  outline:
    'border border-rule bg-surface text-heading rounded-lg px-3.5 py-2 text-[0.85rem] font-semibold cursor-pointer transition-colors hover:not-disabled:bg-[#f5f5f5] hover:not-disabled:border-ink disabled:opacity-60 disabled:cursor-not-allowed focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2',
};

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
}

/**
 * Shared button primitive with explicit non-submit default and variant styling.
 */
export function Button({ variant = 'primary', type = 'button', className = '', ...props }: ButtonProps) {
  return <button type={type} className={`${BUTTON_VARIANTS[variant]} ${className}`.trim()} {...props} />;
}

interface CenteredActionLinkProps extends LinkProps {
  uppercase?: boolean;
}

/**
 * Centered text navigation link styled for auth form secondary actions.
 */
export function CenteredActionLink({ uppercase = false, className = '', children, ...props }: CenteredActionLinkProps) {
  const toneClass = uppercase ? 'font-semibold tracking-[0.04em] uppercase' : 'font-medium';
  return (
    <div className="-mt-0.5 flex justify-center">
      <Link
        className={`inline-block cursor-pointer rounded-md px-2.5 py-1.5 font-sans text-[0.95rem] text-heading no-underline transition-colors hover:bg-[#f4f4f4] focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2 ${toneClass} ${className}`.trim()}
        {...props}
      >
        {children}
      </Link>
    </div>
  );
}

export type BadgeTone = 'neutral' | 'success';

const BADGE_TONES: Record<BadgeTone, string> = {
  neutral: 'bg-[#ededed] text-heading',
  success: 'bg-success-bg text-success',
};

interface BadgeProps {
  tone?: BadgeTone;
  children: ReactNode;
}

/**
 * Compact status pill badge for dashboard metadata and security indicators.
 */
export function Badge({ tone = 'neutral', children }: BadgeProps) {
  return (
    <span className={`rounded-full px-2.5 py-1 text-[0.74rem] font-semibold ${BADGE_TONES[tone]}`}>
      {children}
    </span>
  );
}

/**
 * Monospace pill displaying the current simulated or bound device ID.
 */
export function DeviceCodePill({ deviceId }: { deviceId: string }) {
  return (
    <span className="rounded-[5px] bg-[#f3f3f3] px-[7px] py-[3px] font-mono text-heading">
      {deviceId}
    </span>
  );
}

interface DashboardCardProps {
  id?: string;
  title: string;
  headerRight?: ReactNode;
  children: ReactNode;
}

/**
 * Surface card container with consistent header typography used on the dashboard.
 */
export function DashboardCard({ id, title, headerRight, children }: DashboardCardProps) {
  return (
    <section
      id={id}
      className="rounded-[14px] border border-[#ebebeb] bg-surface px-6 py-[22px] shadow-web-card"
    >
      <div className="mb-[18px] flex items-center justify-between gap-3">
        <h2 className="text-base font-bold text-heading">{title}</h2>
        {headerRight}
      </div>
      {children}
    </section>
  );
}
