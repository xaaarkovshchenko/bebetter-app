import { locale, unitLabel } from './locale.js';
// Anzeige von Gewichten in kg oder lb (Einstellung auf der Settings-Seite).
// Gespeichert wird immer in kg; umgerechnet wird nur für die Anzeige und Eingabe.
export const LB_PER_KG = 2.20462;

const round1 = n => Math.round(n * 10) / 10;

/** kg → Anzeigewert in der gewählten Einheit, eine Nachkommastelle. */
export function toUnit(kg, units) {
  if (kg == null || kg === '' || !Number.isFinite(Number(kg))) return null;
  return round1(units === 'lb' ? Number(kg) * LB_PER_KG : Number(kg));
}

/** Eingabe in der gewählten Einheit → kg mit einer Nachkommastelle (Komma erlaubt). */
export function fromUnit(value, units) {
  const n = Number(String(value).replace(',', '.'));
  if (String(value).trim() === '' || !Number.isFinite(n)) return null;
  return round1(units === 'lb' ? n / LB_PER_KG : n);
}

export function formatWeight(kg, units) {
  const v = toUnit(kg, units);
  return v == null ? '–' : `${v.toLocaleString(locale())} ${units === 'lb' ? 'lb' : unitLabel('kg')}`;
}

/** Gesamtvolumen: ab 1000 kg in Tonnen, in lb mit Tausendertrennung. */
export function formatVolume(kg, units) {
  const n = Number(kg) || 0;
  if (units === 'lb') return `${Math.round(n * LB_PER_KG).toLocaleString(locale())} lb`;
  if (n >= 1000) return `${round1(n / 1000).toLocaleString(locale())} ${unitLabel('t')}`;
  return `${Math.round(n).toLocaleString(locale())} ${unitLabel('kg')}`;
}
