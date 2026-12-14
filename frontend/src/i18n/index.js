// Mehrsprachigkeit mit i18next: eine JSON-Datei je Sprache und Bereich (locales/<sprache>/<bereich>.json).
// Englisch ist die Basis; fehlt ein Text in einer Sprache, erscheint der englische.
import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import { LANGUAGE_CODES, pickLanguage, setLanguage } from '../utils/locale.js';

const STORAGE_KEY = 'bebetter.language';

const files = import.meta.glob('./locales/*/*.json', { eager: true, import: 'default' });
const resources = {};
for (const [path, texts] of Object.entries(files)) {
  const [, lng, ns] = path.match(/locales\/(\w+)\/(\w+)\.json$/);
  (resources[lng] ??= {})[ns] = texts;
}

function storedLanguage() {
  try { return localStorage.getItem(STORAGE_KEY); } catch { return null; }
}

// Zuerst die zuletzt gewählte Sprache dieses Browsers, sonst die Browsersprache
const initial = LANGUAGE_CODES.includes(storedLanguage())
  ? storedLanguage()
  : pickLanguage(typeof navigator === 'undefined' ? [] : navigator.languages ?? [navigator.language]);

function applied(lng) {
  setLanguage(lng);
  if (typeof document !== 'undefined') document.documentElement.lang = lng;
}

i18n.on('languageChanged', applied);
i18n.use(initReactI18next).init({
  resources,
  lng: initial,
  fallbackLng: 'en',
  supportedLngs: LANGUAGE_CODES,
  ns: Object.keys(resources.en),
  defaultNS: 'common',
  interpolation: { escapeValue: false },   // React schützt selbst vor HTML
  returnNull: false,
});
applied(i18n.language);

/** Sprache wechseln und in diesem Browser merken (vor dem Login und als Vorgabe). */
export function changeLanguage(code) {
  if (!LANGUAGE_CODES.includes(code)) return Promise.resolve();
  try { localStorage.setItem(STORAGE_KEY, code); } catch { /* nur für diese Sitzung */ }
  return code === i18n.language ? Promise.resolve() : i18n.changeLanguage(code);
}

/**
 * Meldungen vom Server und aus der Eingabeprüfung kommen als englischer Satz
 * (z. B. "Please enter your name."). Der Satz selbst ist der Schlüssel in locales/<sprache>/messages.json;
 * unbekannte Sätze bleiben englisch.
 */
export function tMessage(text) {
  if (!text || typeof text !== 'string') return text;
  const http = text.match(/^Backend responded with HTTP (\d+)\. Please try again later\.$/);
  if (http) {
    return i18n.t('Backend responded with HTTP {{status}}. Please try again later.',
      { ns: 'messages', keySeparator: false, nsSeparator: false, status: http[1], defaultValue: text });
  }
  return i18n.t(text, { ns: 'messages', keySeparator: false, nsSeparator: false, defaultValue: text });
}

export default i18n;
