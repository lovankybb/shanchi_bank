import { useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { BrandEmblem } from './BrandMark';
import { LanguageSwitcher } from './LanguageSwitcher';
import { AuthAlerts, Button } from './ui';
import { useAuth } from '../context/AuthContext';
import { useI18n } from '../i18n/I18nContext';

/**
 * Shared authenticated shell providing top navigation, language switcher, session polling, and global status alerts.
 */
export function PortalLayout() {
  const navigate = useNavigate();
  const location = useLocation();
  const { t } = useI18n();
  const {
    session,
    loading,
    errorBanner,
    successBanner,
    clearAlerts,
    refreshMeSilently,
    activeTransferCode,
    logout,
  } = useAuth();

  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const lastFocusSyncRef = useRef(0);
  const navRef = useRef<HTMLElement | null>(null);
  const menuButtonRef = useRef<HTMLButtonElement | null>(null);

  const portalNavItems = [
    { to: '/dashboard', label: t('layout.navOverview'), end: true },
    { to: '/security', label: t('layout.navSecurity'), end: false },
  ] as const;

  const hasPendingTransfer = Boolean(session?.pendingTransfer);
  const shouldPollSession = Boolean(activeTransferCode) || hasPendingTransfer;

  useEffect(() => {
    setMobileMenuOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    if (!mobileMenuOpen) return;
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setMobileMenuOpen(false);
        menuButtonRef.current?.focus();
      }
    };
    const handlePointerDown = (e: PointerEvent) => {
      if (navRef.current && e.target instanceof Node && !navRef.current.contains(e.target)) {
        setMobileMenuOpen(false);
      }
    };
    document.addEventListener('keydown', handleKeyDown);
    document.addEventListener('pointerdown', handlePointerDown);
    return () => {
      document.removeEventListener('keydown', handleKeyDown);
      document.removeEventListener('pointerdown', handlePointerDown);
    };
  }, [mobileMenuOpen]);

  useEffect(() => {
    if (!shouldPollSession) return;
    const poller = window.setInterval(() => {
      void refreshMeSilently();
    }, 4000);
    return () => window.clearInterval(poller);
  }, [refreshMeSilently, shouldPollSession]);

  useEffect(() => {
    const handleWindowFocus = () => {
      const now = Date.now();
      if (now - lastFocusSyncRef.current < 2500) return;
      lastFocusSyncRef.current = now;
      void refreshMeSilently();
    };
    window.addEventListener('focus', handleWindowFocus);
    return () => window.removeEventListener('focus', handleWindowFocus);
  }, [refreshMeSilently]);

  if (!session) {
    return null;
  }

  const user = session.user;

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <div className="flex min-h-screen flex-col bg-page">
      <header className="sticky top-0 z-20 border-b border-[#e6e6e6] bg-white/94 backdrop-blur-sm">
        <div className="relative mx-auto flex w-full max-w-[1200px] items-center justify-between gap-4 px-4 py-3 sm:px-6 sm:py-3.5">
          <Link
            to="/dashboard"
            onClick={clearAlerts}
            className="flex shrink-0 items-center gap-3 rounded-lg no-underline focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2"
          >
            <BrandEmblem size="sm" />
            <div>
              <div className="font-serif text-base font-bold tracking-[0.05em] text-heading">{t('common.brandName')}</div>
              <div className="text-[0.74rem] text-muted">{t('common.portalSubtitle')}</div>
            </div>
          </Link>

          <nav ref={navRef} className="flex items-center" aria-label={t('layout.navAriaLabel')}>
            <button
              ref={menuButtonRef}
              type="button"
              className="relative inline-flex cursor-pointer items-center gap-2 rounded-lg border border-rule bg-surface px-3 py-2 text-[0.84rem] font-semibold text-heading transition-colors hover:bg-[#f5f5f5] focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2 min-[768px]:hidden"
              aria-expanded={mobileMenuOpen}
              aria-controls="portal-primary-nav"
              onClick={() => setMobileMenuOpen((prev) => !prev)}
            >
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                <line x1="3" y1="6" x2="21" y2="6" />
                <line x1="3" y1="12" x2="21" y2="12" />
                <line x1="3" y1="18" x2="21" y2="18" />
              </svg>
              <span>{t('layout.menuButton')}</span>
              {hasPendingTransfer && (
                <span
                  className="h-2 w-2 rounded-full bg-[#d97706]"
                  aria-label={t('layout.pendingSwitchBadgeLabel')}
                />
              )}
            </button>

            <ul
              id="portal-primary-nav"
              className={`${
                mobileMenuOpen
                  ? 'absolute inset-x-4 top-full mt-2 flex flex-col gap-1.5 rounded-xl border border-[#e5e5e5] bg-surface p-2.5 shadow-card'
                  : 'hidden'
              } min-[768px]:static min-[768px]:mt-0 min-[768px]:flex min-[768px]:flex-row min-[768px]:items-center min-[768px]:gap-2 min-[768px]:border-0 min-[768px]:bg-transparent min-[768px]:p-0 min-[768px]:shadow-none`}
            >
              {portalNavItems.map((item) => (
                <li key={item.to}>
                  <NavLink
                    to={item.to}
                    end={item.end}
                    onClick={() => {
                      clearAlerts();
                      setMobileMenuOpen(false);
                    }}
                    className={({ isActive }) =>
                      `flex items-center justify-between gap-2 rounded-lg border px-3.5 py-2 text-sm font-medium whitespace-nowrap no-underline transition-colors focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2 ${
                        isActive
                          ? 'border-ink bg-ink text-white forced-colors:border-[Highlight]'
                          : 'border-transparent text-secondary hover:bg-[#f2f2f2] hover:text-ink'
                      }`
                    }
                  >
                    <span>{item.label}</span>
                    {item.to === '/security' && hasPendingTransfer && (
                      <span
                        className="rounded-full bg-[#fef3c7] px-2 py-0.5 text-[0.7rem] font-semibold text-[#92400e]"
                        aria-label={t('layout.pendingTransferNavLabel')}
                      >
                        1
                      </span>
                    )}
                  </NavLink>
                </li>
              ))}
            </ul>
          </nav>

          <div className="flex shrink-0 items-center gap-3">
            <LanguageSwitcher />
            <div className="hidden flex-col items-end leading-tight sm:flex">
              <span className="text-[0.85rem] font-semibold text-heading">
                {user?.fullName || t('common.customerFallback')}
              </span>
              <span className="text-xs text-muted">{user?.phoneNumber}</span>
            </div>
            <Button variant="outline" onClick={handleLogout} disabled={loading}>
              {t('layout.logout')}
            </Button>
          </div>
        </div>
      </header>

      <main className="mx-auto w-full max-w-[1200px] px-4 pt-5 pb-10 sm:px-6 sm:pt-7 sm:pb-14">
        <AuthAlerts errorBanner={errorBanner} successBanner={successBanner} />
        <Outlet />
      </main>
    </div>
  );
}
