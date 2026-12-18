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

/**
 * Sprache des Telegram-Kontos, wenn die Seite in Telegram geöffnet wurde (Knopf „Training öffnen“ oder Menü-Knopf).
 * Telegram hängt dann #tgWebAppData=… an die Adresse; darin steht user={"language_code":"de",…}.
 * Ohne Telegram oder bei unbekannter Sprache: null.
 */
export function telegramLanguage(hash = '', webApp = undefined) {
  const fromScript = webApp?.initDataUnsafe?.user?.language_code;
  if (fromScript) return supportedOrNull(fromScript);
  try {
    const data = new URLSearchParams(String(hash).replace(/^#/, '')).get('tgWebAppData');
    if (!data) return null;
    const user = new URLSearchParams(data).get('user');
    return user ? supportedOrNull(JSON.parse(user).language_code) : null;
  } catch {
    return null;
  }
}

function supportedOrNull(tag) {
  const code = String(tag || '').toLowerCase().split(/[-_]/)[0];
  return LANGUAGE_CODES.includes(code) ? code : null;
}

/**
 * Sprache beim Öffnen der App: 1. selbst gewählte Sprache (gespeichert), 2. Telegram-Sprache, wenn in Telegram geöffnet,
 * 3. Sprache des Geräts/Browsers, 4. Englisch.
 */
export function initialLanguage({ stored, telegram, device = [] }) {
  if (LANGUAGE_CODES.includes(stored)) return stored;
  if (LANGUAGE_CODES.includes(telegram)) return telegram;
  return pickLanguage(device);
}

// Einheitenzeichen: auf Russisch und Ukrainisch kyrillisch (кг, см, т)
const CYRILLIC_UNITS = { kg: 'кг', cm: 'см', t: 'т' };
export const unitLabel = unit => (['ru', 'uk'].includes(current) && CYRILLIC_UNITS[unit]) || unit;

export const formatNumber = (n, options) => Number(n).toLocaleString(locale(), options);

/** Datum (yyyy-mm-dd oder ISO-Zeitpunkt) in der aktuellen Sprache. */
export function formatDate(iso, options) {
  const date = /^\d{4}-\d{2}-\d{2}$/.test(iso) ? new Date(`${iso}T12:00:00`) : new Date(iso);
  return date.toLocaleDateString(locale(), options);
}
