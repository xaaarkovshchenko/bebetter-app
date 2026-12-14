// Sprache und Zahlen-/Datumsformat der App. Ohne React, damit utils und Tests es nutzen können;
// i18n/index.js setzt die aktuelle Sprache bei jedem Wechsel.
export const LANGUAGES = [
  { code: 'en', name: 'English', locale: 'en-GB' },
  { code: 'de', name: 'Deutsch', locale: 'de-DE' },
  { code: 'ru', name: 'Русский', locale: 'ru-RU' },
  { code: 'uk', name: 'Українська', locale: 'uk-UA' },
];
export const LANGUAGE_CODES = LANGUAGES.map(l => l.code);

let current = 'en';

export function setLanguage(code) {
  current = LANGUAGE_CODES.includes(code) ? code : 'en';
}

export const language = () => current;

/** Locale für Intl (Zahlen, Daten): en-GB, de-DE, ru-RU, uk-UA. */
export const locale = () => LANGUAGES.find(l => l.code === current).locale;

/** Erste unterstützte Sprache aus einer Liste wie navigator.languages ("de-AT" → de), sonst Englisch. */
export function pickLanguage(candidates = []) {
  for (const tag of candidates) {
    const code = String(tag || '').toLowerCase().split('-')[0];
    if (LANGUAGE_CODES.includes(code)) return code;
  }
  return 'en';
}

// Einheitenzeichen: auf Russisch und Ukrainisch kyrillisch (кг, см, т); lb bleibt
const CYRILLIC_UNITS = { kg: 'кг', cm: 'см', t: 'т' };
export const unitLabel = unit => (['ru', 'uk'].includes(current) && CYRILLIC_UNITS[unit]) || unit;

export const formatNumber = (n, options) => Number(n).toLocaleString(locale(), options);

/** Datum (yyyy-mm-dd oder ISO-Zeitpunkt) in der aktuellen Sprache. */
export function formatDate(iso, options) {
  const date = /^\d{4}-\d{2}-\d{2}$/.test(iso) ? new Date(`${iso}T12:00:00`) : new Date(iso);
  return date.toLocaleDateString(locale(), options);
}
