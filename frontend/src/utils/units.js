import { locale, unitLabel } from './locale.js';
// Anzeige von Gewichten: die App rechnet nur in kg (keine Umschaltung auf lb).

const round1 = n => Math.round(n * 10) / 10;

/** Gewicht in kg als Zahl mit einer Nachkommastelle, sonst null. */
export function roundKg(kg) {
  if (kg == null || kg === '' || !Number.isFinite(Number(kg))) return null;
  return round1(Number(kg));
}

/** Eingabe in kg → Zahl mit einer Nachkommastelle (Komma erlaubt), sonst null. */
export function parseKg(value) {
  const n = Number(String(value).replace(',', '.'));
  if (String(value).trim() === '' || !Number.isFinite(n)) return null;
  return round1(n);
}

export function formatWeight(kg) {
  const v = roundKg(kg);
  return v == null ? '–' : `${v.toLocaleString(locale())} ${unitLabel('kg')}`;
}

/** Gesamtvolumen: ab 1000 kg in Tonnen. */
export function formatVolume(kg) {
  const n = Number(kg) || 0;
  if (n >= 1000) return `${round1(n / 1000).toLocaleString(locale())} ${unitLabel('t')}`;
  return `${Math.round(n).toLocaleString(locale())} ${unitLabel('kg')}`;
}
