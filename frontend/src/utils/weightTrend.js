// Körpergewicht-Verlauf: Zeitraum filtern, Veränderung und Farbe je Trainingsziel.
export const RANGES = [
  { key: '8w', label: '8 W', days: 56 },
  { key: '3m', label: '3 M', days: 91 },
  { key: '1y', label: '1 Y', days: 365 },
  { key: 'all', label: 'All', days: null },
];

const dayMs = 86400000;
const toTime = iso => new Date(`${iso}T12:00:00Z`).getTime();

/** Einträge im Zeitraum bis heute (älteste zuerst). */
export function inRange(entries, today, days) {
  if (days == null) return entries;
  const from = toTime(today) - days * dayMs;
  return entries.filter(e => toTime(e.date) >= from);
}

/** Veränderung vom ersten zum letzten Eintrag (kg, eine Nachkommastelle) oder null. */
export function change(entries) {
  if (entries.length < 2) return null;
  return Math.round((Number(entries.at(-1).weight) - Number(entries[0].weight)) * 10) / 10;
}

/**
 * good / bad / neutral: Bei Fettabbau ist weniger gut, bei Muskelaufbau mehr.
 * Bei Gesundheit (oder ohne Ziel) bleibt die Farbe neutral.
 */
export function tone(delta, goal) {
  if (delta == null || delta === 0) return 'neutral';
  if (goal === 'fat_loss') return delta < 0 ? 'good' : 'bad';
  if (goal === 'muscle_gain') return delta > 0 ? 'good' : 'bad';
  return 'neutral';
}

/** Abstand zum Zielgewicht in kg (immer positiv) oder null. */
export function toGoal(current, goalWeight) {
  if (current == null || goalWeight == null) return null;
  return Math.round(Math.abs(Number(current) - Number(goalWeight)) * 10) / 10;
}
