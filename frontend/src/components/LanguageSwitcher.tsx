import { useI18n } from '../i18n/I18nContext';
import type { Language } from '../i18n/types';

const LANGUAGES: readonly { code: Language; label: string }[] = [
  { code: 'vi', label: 'VI' },
  { code: 'en', label: 'EN' },
];

/**
 * Compact segmented language toggle switching UI copy and backend Accept-Language header.
 */
export function LanguageSwitcher({ className = '' }: { className?: string }) {
  const { lang, setLang, t } = useI18n();

  return (
    <div
      role="group"
      aria-label={t('common.languageGroupLabel')}
      className={`inline-flex items-center rounded-lg border border-rule bg-surface p-0.5 ${className}`.trim()}
    >
      {LANGUAGES.map((item) => {
        const active = lang === item.code;
        return (
          <button
            key={item.code}
            type="button"
            aria-pressed={active}
            onClick={() => setLang(item.code)}
            className={`cursor-pointer rounded-md px-2 py-1 text-[0.72rem] font-semibold tracking-[0.04em] transition-colors focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2 ${
              active
                ? 'bg-ink text-white'
                : 'bg-transparent text-secondary hover:bg-[#f2f2f2] hover:text-heading'
            }`}
          >
            {item.label}
          </button>
        );
      })}
    </div>
  );
}
