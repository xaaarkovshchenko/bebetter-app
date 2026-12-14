// Fragen und Hilfsfunktionen der Ernährungsseite (ohne React, damit testbar)
import i18n from '../i18n/index.js';
import { formatNumber } from './locale.js';

const t = (key, options) => i18n.t(key, options);
// Eintrag mit Wert und Text; Text und Hinweis werden beim Lesen übersetzt (also in der aktuellen Sprache)
const option = (value, key, hint) => ({
  value,
  get label() { return t(`nutrition:${key}`); },
  ...(hint ? { get hint() { return t(`nutrition:${hint}`); } } : {}),
});

export const DIETS = ['omnivore', 'vegetarian', 'vegan', 'pescatarian'].map(v => option(v, `diet.${v}`));

export const ALLERGENS = ['lactose', 'gluten', 'tree_nuts', 'peanuts', 'egg', 'soy', 'fish', 'shellfish']
  .map(v => option(v, `allergen.${v}`));

export const MEAL_COUNTS = [
  option(3, 'meals.three', 'meals.threeHint'),
  option(4, 'meals.four', 'meals.fourHint'),
  option(5, 'meals.five', 'meals.fiveHint'),
];

export const ACTIVITIES = [
  option('sedentary', 'activity.sedentary', 'activity.sedentaryHint'),
  option('moderate', 'activity.moderate', 'activity.moderateHint'),
  option('active', 'activity.active', 'activity.activeHint'),
];

// Objekt mit einem übersetzten Text je Schlüssel (wird beim Lesen übersetzt)
const labels = (codes, prefix) => Object.defineProperties({}, Object.fromEntries(codes.map(c => [c, {
  enumerable: true, get: () => t(`${prefix}.${c}`),
}])));
export const SLOT_LABELS = labels(['breakfast', 'lunch', 'dinner', 'snack'], 'nutrition:slot');
export const GOAL_LABELS = labels(['muscle_gain', 'fat_loss', 'health'], 'common:goal');

// Die vorbereiteten Fragen des Assistenten, in dieser Reihenfolge
export const QUESTIONS = ['diet', 'allergies', 'dislikes', 'mealsPerDay', 'dailyActivity'].map(key => ({
  key,
  get text() { return t(`nutrition:question.${key}`); },
}));

export const EMPTY_ANSWERS = { diet: null, allergies: [], dislikes: '', mealsPerDay: null, dailyActivity: null };

const labelOf = (list, value) => list.find(o => o.value === value)?.label ?? String(value);

// Antwort des Nutzers als kurze Chat-Blase
export function answerText(key, answers) {
  switch (key) {
    case 'diet': return labelOf(DIETS, answers.diet);
    case 'allergies': return answers.allergies.length
      ? answers.allergies.map(a => labelOf(ALLERGENS, a)).join(', ') : t('nutrition:answer.none');
    case 'dislikes': return answers.dislikes.trim() || t('nutrition:answer.nothing');
    case 'mealsPerDay': return labelOf(MEAL_COUNTS, answers.mealsPerDay);
    case 'dailyActivity': return labelOf(ACTIVITIES, answers.dailyActivity);
    default: return '';
  }
}

// Gleiche Regeln wie im Dienst (InputGuard): nur Lebensmittelnamen, höchstens 10, je höchstens 30 Zeichen,
// keine Wörter, mit denen jemand die KI umlenken will
const BLOCKED = ['ignore', 'instruction', 'prompt', 'system', 'password', 'token', 'secret', 'admin', 'user',
  'email', 'api', 'key', 'assistant', 'pretend', 'forget'];

export function dislikesError(text) {
  const items = (text ?? '').split(',').map(s => s.trim()).filter(Boolean);
  if (items.length > 10) return t('nutrition:dislikesTooMany');
  const blocked = item => item.toLowerCase().split(/[\s'-]+/)
    .some(word => BLOCKED.includes(word) || BLOCKED.includes(word.replace(/s$/, '')));
  if (items.some(i => i.length > 30 || !/^\p{L}[\p{L} '-]*$/u.test(i) || blocked(i)))
    return t('nutrition:dislikesInvalid');
  return '';
}

export function toAnswers(preferences) {
  if (!preferences) return { ...EMPTY_ANSWERS };
  return {
    diet: preferences.diet,
    allergies: [...(preferences.allergies ?? [])],
    dislikes: preferences.dislikes ?? '',
    mealsPerDay: preferences.mealsPerDay,
    dailyActivity: preferences.dailyActivity,
  };
}

// Anteil am Tagesziel für die Fortschrittsbalken (0–100, nie über 100)
export function percent(value, target) {
  if (!target || target <= 0) return 0;
  return Math.max(0, Math.min(100, Math.round((value / target) * 100)));
}

export function macroLine(m) {
  return t('nutrition:macroLine', {
    kcal: formatNumber(m.kcal), protein: formatNumber(m.proteinG), carbs: formatNumber(m.carbsG), fat: formatNumber(m.fatG),
  });
}

// kind: 'photos' (Foto-Schätzungen) oder 'ideas' (Mahlzeitenideen)
export function usageText(left, limit, kind) {
  return left === 0 ? t(`nutrition:usage.${kind}.none`) : t(`nutrition:usage.${kind}.left`, { left, limit });
}

// Manueller Tagebucheintrag: Felder prüfen und als Zahlen liefern
export function parseManualEntry(form) {
  const errors = {};
  const description = (form.description ?? '').trim();
  if (!description) errors.description = t('nutrition:manual.enterFood');
  else if (description.length > 120) errors.description = t('nutrition:manual.tooLong');
  const numbers = {};
  for (const [key, max] of [['kcal', 5000], ['protein', 500], ['carbs', 1000], ['fat', 500]]) {
    const raw = String(form[key] ?? '').trim();
    if (raw === '' && key !== 'kcal') { numbers[key] = 0; continue; }
    const value = Number(raw);
    if (raw === '' || !Number.isInteger(value) || value < 0 || value > max)
      errors[key] = t('nutrition:manual.number', { max });
    else numbers[key] = value;
  }
  return Object.keys(errors).length ? { errors } : { value: { description, ...numbers } };
}

export const PORTIONS = [0.5, 0.75, 1, 1.25, 1.5];
export const CONFIDENCE_TEXT = labels(['high', 'medium', 'low'], 'nutrition:confidence');

export function portionLabel(factor) {
  return { 0.5: '½', 0.75: '¾', 1: '1×', 1.25: '1¼', 1.5: '1½' }[factor] ?? `${factor}×`;
}

// Schätzung auf die gewählte Portion umrechnen (ganze Zahlen)
export function scaleMacros(m, factor) {
  const r = v => Math.round(v * factor);
  return { kcal: r(m.kcal), proteinG: r(m.proteinG), carbsG: r(m.carbsG), fatG: r(m.fatG) };
}

// Tagebucheintrag aus einer geprüften Fotoschätzung
export function photoEntry(estimate, factor, override) {
  const m = override ?? scaleMacros(estimate.total, factor);
  const name = (estimate.dish || t('nutrition:photo.defaultName')).slice(0, 120);
  return { description: name, kcal: m.kcal, protein: m.proteinG, carbs: m.carbsG, fat: m.fatG,
    source: 'photo', confidence: estimate.confidence };
}

// Vorgeschlagene Uhrzeit je Mahlzeit; bei zwei Snacks Vormittag und Nachmittag
const SLOT_TIMES = { breakfast: '7:30', lunch: '12:30', dinner: '18:30' };

export function mealTimes(meals) {
  const snacks = meals.filter(m => m.slot === 'snack').length;
  let snackIndex = 0;
  return meals.map(m => {
    if (m.slot !== 'snack') return SLOT_TIMES[m.slot] ?? '';
    snackIndex += 1;
    return snacks > 1 && snackIndex === 1 ? '10:00' : '15:30';
  });
}
