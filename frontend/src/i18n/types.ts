export type Language = 'vi' | 'en';

export const LANGUAGE_STORAGE_KEY = 'shanchi_lang';

export function getStoredLanguage(): Language {
  try {
    const saved = localStorage.getItem(LANGUAGE_STORAGE_KEY);
    if (saved === 'en' || saved === 'vi') {
      return saved;
    }
  } catch {
    // localStorage unavailable
  }
  return 'vi';
}

export function saveStoredLanguage(lang: Language): void {
  try {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, lang);
  } catch {
    // localStorage unavailable
  }
}
