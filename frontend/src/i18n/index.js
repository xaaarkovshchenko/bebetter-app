// Mehrsprachigkeit mit i18next: eine JSON-Datei je Sprache und Bereich (locales/<sprache>/<bereich>.json).
// Englisch ist die Basis; fehlt ein Text in einer Sprache, erscheint der englische.
import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import { LANGUAGE_CODES, initialLanguage, setLanguage, telegramLanguage } from '../utils/locale.js';
import en_common from './locales/en/common.json' with { type: 'json' };
import en_auth from './locales/en/auth.json' with { type: 'json' };
import en_onboarding from './locales/en/onboarding.json' with { type: 'json' };
import en_settings from './locales/en/settings.json' with { type: 'json' };
import en_profile from './locales/en/profile.json' with { type: 'json' };
import en_messages from './locales/en/messages.json' with { type: 'json' };
import en_training from './locales/en/training.json' with { type: 'json' };
import en_home from './locales/en/home.json' with { type: 'json' };
import en_records from './locales/en/records.json' with { type: 'json' };
import en_catalog from './locales/en/catalog.json' with { type: 'json' };
import en_exercises from './locales/en/exercises.json' with { type: 'json' };
import en_nutrition from './locales/en/nutrition.json' with { type: 'json' };
import en_legal from './locales/en/legal.json' with { type: 'json' };
import de_common from './locales/de/common.json' with { type: 'json' };
import de_auth from './locales/de/auth.json' with { type: 'json' };
import de_onboarding from './locales/de/onboarding.json' with { type: 'json' };
import de_settings from './locales/de/settings.json' with { type: 'json' };
import de_profile from './locales/de/profile.json' with { type: 'json' };
import de_messages from './locales/de/messages.json' with { type: 'json' };
import de_training from './locales/de/training.json' with { type: 'json' };
import de_home from './locales/de/home.json' with { type: 'json' };
import de_records from './locales/de/records.json' with { type: 'json' };
import de_catalog from './locales/de/catalog.json' with { type: 'json' };
import de_exercises from './locales/de/exercises.json' with { type: 'json' };
import de_nutrition from './locales/de/nutrition.json' with { type: 'json' };
import de_legal from './locales/de/legal.json' with { type: 'json' };
import ru_common from './locales/ru/common.json' with { type: 'json' };
import ru_auth from './locales/ru/auth.json' with { type: 'json' };
import ru_onboarding from './locales/ru/onboarding.json' with { type: 'json' };
import ru_settings from './locales/ru/settings.json' with { type: 'json' };
import ru_profile from './locales/ru/profile.json' with { type: 'json' };
import ru_messages from './locales/ru/messages.json' with { type: 'json' };
import ru_training from './locales/ru/training.json' with { type: 'json' };
import ru_home from './locales/ru/home.json' with { type: 'json' };
import ru_records from './locales/ru/records.json' with { type: 'json' };
import ru_catalog from './locales/ru/catalog.json' with { type: 'json' };
import ru_exercises from './locales/ru/exercises.json' with { type: 'json' };
import ru_nutrition from './locales/ru/nutrition.json' with { type: 'json' };
import ru_legal from './locales/ru/legal.json' with { type: 'json' };
import uk_common from './locales/uk/common.json' with { type: 'json' };
import uk_auth from './locales/uk/auth.json' with { type: 'json' };
import uk_onboarding from './locales/uk/onboarding.json' with { type: 'json' };
import uk_settings from './locales/uk/settings.json' with { type: 'json' };
import uk_profile from './locales/uk/profile.json' with { type: 'json' };
import uk_messages from './locales/uk/messages.json' with { type: 'json' };
import uk_training from './locales/uk/training.json' with { type: 'json' };
import uk_home from './locales/uk/home.json' with { type: 'json' };
import uk_records from './locales/uk/records.json' with { type: 'json' };
import uk_catalog from './locales/uk/catalog.json' with { type: 'json' };
import uk_exercises from './locales/uk/exercises.json' with { type: 'json' };
import uk_nutrition from './locales/uk/nutrition.json' with { type: 'json' };
import uk_legal from './locales/uk/legal.json' with { type: 'json' };

const STORAGE_KEY = 'bebetter.language';

// Explizite Importe (statt import.meta.glob), damit auch die Tests unter Node die Texte nutzen können
const resources = {
  en: { common: en_common, auth: en_auth, onboarding: en_onboarding, settings: en_settings, profile: en_profile, messages: en_messages, training: en_training, home: en_home, records: en_records, catalog: en_catalog, exercises: en_exercises, nutrition: en_nutrition, legal: en_legal },
  de: { common: de_common, auth: de_auth, onboarding: de_onboarding, settings: de_settings, profile: de_profile, messages: de_messages, training: de_training, home: de_home, records: de_records, catalog: de_catalog, exercises: de_exercises, nutrition: de_nutrition, legal: de_legal },
  ru: { common: ru_common, auth: ru_auth, onboarding: ru_onboarding, settings: ru_settings, profile: ru_profile, messages: ru_messages, training: ru_training, home: ru_home, records: ru_records, catalog: ru_catalog, exercises: ru_exercises, nutrition: ru_nutrition, legal: ru_legal },
  uk: { common: uk_common, auth: uk_auth, onboarding: uk_onboarding, settings: uk_settings, profile: uk_profile, messages: uk_messages, training: uk_training, home: uk_home, records: uk_records, catalog: uk_catalog, exercises: uk_exercises, nutrition: uk_nutrition, legal: uk_legal },
};

function storedLanguage() {
  try { return localStorage.getItem(STORAGE_KEY); } catch { return null; }
}

// Zuerst die selbst gewählte Sprache, sonst die Telegram-Sprache (in Telegram geöffnet), sonst die Gerätesprache
const initial = typeof window === 'undefined' ? 'en' : initialLanguage({
  stored: storedLanguage(),
  telegram: telegramLanguage(window.location?.hash, window.Telegram?.WebApp),
  device: typeof navigator === 'undefined' ? [] : navigator.languages ?? [navigator.language],
});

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

const PENDING_KEY = 'bebetter.language.chosen';

/** Vor dem Login (Login, Registrierung) gewählt: gilt sofort und wird nach dem Login ins Konto übernommen. */
export function chooseLanguageBeforeLogin(code) {
  if (!LANGUAGE_CODES.includes(code)) return Promise.resolve();
  try { localStorage.setItem(PENDING_KEY, code); } catch { /* dann nur auf diesem Gerät */ }
  return changeLanguage(code);
}

/** Vor dem Login gewählte Sprache (einmal), danach vergessen. */
export function takeLanguageChosenBeforeLogin() {
  try {
    const code = localStorage.getItem(PENDING_KEY);
    localStorage.removeItem(PENDING_KEY);
    return LANGUAGE_CODES.includes(code) ? code : null;
  } catch {
    return null;
  }
}

/**
 * Meldungen vom Server und aus der Eingabeprüfung kommen als englischer Satz
 * (z. B. "Please enter your name."). Der Satz selbst ist der Schlüssel in locales/<sprache>/messages.json;
 * unbekannte Sätze bleiben englisch.
 */
// Meldungen mit eingebauten Zahlen oder Namen: Muster -> englischer Satz mit Platzhaltern (Schlüssel in messages.json)
const TEMPLATES = [
  [/^Backend responded with HTTP (\d+)\. Please try again later\.$/, 'Backend responded with HTTP {{status}}. Please try again later.', 'status'],
  [/^You have used all (\d+) meal idea sets for today\. Try again tomorrow\.$/, 'You have used all {{a}} meal idea sets for today. Try again tomorrow.', 'a'],
  [/^You have used all (\d+) photo estimates for today\. You can still add food manually\.$/, 'You have used all {{a}} photo estimates for today. You can still add food manually.', 'a'],
  [/^No (breakfast|lunch|dinner|snack) fits your preferences\. Please remove a dislike or allergy\.$/, 'No {{a}} fits your preferences. Please remove a dislike or allergy.', 'a'],
];

export function tMessage(text) {
  if (!text || typeof text !== 'string') return text;
  const options = { ns: 'messages', keySeparator: false, nsSeparator: false, defaultValue: text };
  for (const [pattern, key, name = 'a'] of TEMPLATES) {
    const match = text.match(pattern);
    if (!match) continue;
    // Name der Mahlzeit in der Sprache der Oberfläche (breakfast -> Frühstück)
    const value = /^(breakfast|lunch|dinner|snack)$/.test(match[1]) ? i18n.t(`nutrition:slot.${match[1]}`) : match[1];
    return i18n.t(key, { ...options, [name]: value });
  }
  return i18n.t(text, options);
}

export default i18n;


/**
 * Antworten der API enthalten Übungen als { exerciseId, name } (Name englisch aus unserem Katalog).
 * Hier wird der Name in die aktuelle Sprache gesetzt; unbekannte Übungen (z. B. ältere Pläne) bleiben wie geliefert.
 */
export function translateExerciseNames(data) {
  if (Array.isArray(data)) { data.forEach(translateExerciseNames); return data; }
  if (!data || typeof data !== 'object') return data;
  if (typeof data.exerciseId === 'string' && typeof data.name === 'string' && i18n.exists(`exercises:${data.exerciseId}`)) {
    data.nameEn = data.name;   // englischer Name bleibt für die Suche erhalten
    data.name = i18n.t(`exercises:${data.exerciseId}`);
  }
  for (const value of Object.values(data)) if (value && typeof value === 'object') translateExerciseNames(value);
  return data;
}
