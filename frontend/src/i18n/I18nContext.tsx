import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import { en } from './en';
import { getStoredLanguage, saveStoredLanguage, type Language } from './types';
import { vi, type TranslationMessages } from './vi';

const DICTIONARIES: Record<Language, TranslationMessages> = { vi, en };

type Primitive = string | number | boolean;

type DotPaths<T, Prefix extends string = ''> = {
  [K in keyof T & string]: T[K] extends string
    ? `${Prefix}${K}`
    : DotPaths<T[K], `${Prefix}${K}.`>;
}[keyof T & string];

export type TranslationKey = DotPaths<TranslationMessages>;

function lookupMessage(messages: TranslationMessages, key: string): string {
  const parts = key.split('.');
  let cursor: unknown = messages;
  for (const part of parts) {
    if (cursor && typeof cursor === 'object' && part in cursor) {
      cursor = (cursor as Record<string, unknown>)[part];
    } else {
      return key;
    }
  }
  return typeof cursor === 'string' ? cursor : key;
}

export function formatTranslation(
  template: string,
  vars?: Record<string, Primitive>,
): string {
  if (!vars) return template;
  return template.replace(/\{(\w+)\}/g, (_, token: string) =>
    token in vars ? String(vars[token]) : `{${token}}`,
  );
}

export function translateForLanguage(
  lang: Language,
  key: TranslationKey,
  vars?: Record<string, Primitive>,
): string {
  return formatTranslation(lookupMessage(DICTIONARIES[lang], key), vars);
}

interface I18nContextValue {
  lang: Language;
  setLang: (next: Language) => void;
  t: (key: TranslationKey, vars?: Record<string, Primitive>) => string;
}

const I18nContext = createContext<I18nContextValue | null>(null);

export function I18nProvider({ children }: { children: ReactNode }) {
  const [lang, setLangState] = useState<Language>(() => getStoredLanguage());

  useEffect(() => {
    document.documentElement.lang = lang;
    saveStoredLanguage(lang);
  }, [lang]);

  const setLang = useCallback((next: Language) => {
    setLangState(next);
  }, []);

  const t = useCallback(
    (key: TranslationKey, vars?: Record<string, Primitive>) =>
      translateForLanguage(lang, key, vars),
    [lang],
  );

  return (
    <I18nContext.Provider value={{ lang, setLang, t }}>
      {children}
    </I18nContext.Provider>
  );
}

export function useI18n(): I18nContextValue {
  const ctx = useContext(I18nContext);
  if (!ctx) {
    throw new Error('useI18n must be used inside I18nProvider');
  }
  return ctx;
}

export function useDocumentTitle(title: string): void {
  useEffect(() => {
    document.title = title;
  }, [title]);
}
