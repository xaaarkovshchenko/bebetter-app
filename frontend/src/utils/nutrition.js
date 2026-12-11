// Fragen und Hilfsfunktionen der Ernährungsseite (ohne React, damit testbar)

export const DIETS = [
  { value: 'omnivore', label: 'Everything' },
  { value: 'vegetarian', label: 'Vegetarian' },
  { value: 'vegan', label: 'Vegan' },
  { value: 'pescatarian', label: 'Pescatarian' },
];

export const ALLERGENS = [
  { value: 'lactose', label: 'Lactose' },
  { value: 'gluten', label: 'Gluten' },
  { value: 'tree_nuts', label: 'Tree nuts' },
  { value: 'peanuts', label: 'Peanuts' },
  { value: 'egg', label: 'Egg' },
  { value: 'soy', label: 'Soy' },
  { value: 'fish', label: 'Fish' },
  { value: 'shellfish', label: 'Shellfish' },
];

export const MEAL_COUNTS = [
  { value: 3, label: '3 meals', hint: 'Breakfast, lunch, dinner' },
  { value: 4, label: '3 meals + snack', hint: 'Recommended' },
  { value: 5, label: '3 meals + 2 snacks', hint: 'Smaller portions' },
];

export const ACTIVITIES = [
  { value: 'sedentary', label: 'Mostly sitting', hint: 'Office, studying' },
  { value: 'moderate', label: 'Mixed', hint: 'Standing and walking a lot' },
  { value: 'active', label: 'Physical work', hint: 'Construction, care, delivery' },
];

export const SLOT_LABELS = { breakfast: 'Breakfast', lunch: 'Lunch', dinner: 'Dinner', snack: 'Snack' };
export const GOAL_LABELS = { muscle_gain: 'Muscle gain', fat_loss: 'Fat loss', health: 'Health' };

// Die vorbereiteten Fragen des Assistenten, in dieser Reihenfolge
export const QUESTIONS = [
  { key: 'diet', text: 'Which diet do you follow?' },
  { key: 'allergies', text: 'Do you have any allergies or intolerances? Pick all that apply.' },
  { key: 'dislikes', text: 'Is there any food you don\'t like? Type it separated by commas, or skip.' },
  { key: 'mealsPerDay', text: 'How many meals do you want per day?' },
  { key: 'dailyActivity', text: 'How active are you outside your workouts?' },
];

export const EMPTY_ANSWERS = { diet: null, allergies: [], dislikes: '', mealsPerDay: null, dailyActivity: null };

const labelOf = (list, value) => list.find(o => o.value === value)?.label ?? String(value);

// Antwort des Nutzers als kurze Chat-Blase
export function answerText(key, answers) {
  switch (key) {
    case 'diet': return labelOf(DIETS, answers.diet);
    case 'allergies': return answers.allergies.length
      ? answers.allergies.map(a => labelOf(ALLERGENS, a)).join(', ') : 'None';
    case 'dislikes': return answers.dislikes.trim() || 'Nothing';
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
  if (items.length > 10) return 'Please enter at most 10 foods.';
  const blocked = item => item.toLowerCase().split(/[\s'-]+/)
    .some(word => BLOCKED.includes(word) || BLOCKED.includes(word.replace(/s$/, '')));
  if (items.some(i => i.length > 30 || !/^\p{L}[\p{L} '-]*$/u.test(i) || blocked(i)))
    return 'Please enter only food names, separated by commas.';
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
  return `${m.kcal} kcal · ${m.proteinG} g protein · ${m.carbsG} g carbs · ${m.fatG} g fat`;
}

export function usageText(left, limit, what) {
  return left === 0
    ? `No ${what} left today. New ones tomorrow.`
    : `${left} of ${limit} ${what} left today`;
}

// Manueller Tagebucheintrag: Felder prüfen und als Zahlen liefern
export function parseManualEntry(form) {
  const errors = {};
  const description = (form.description ?? '').trim();
  if (!description) errors.description = 'Enter what you ate.';
  else if (description.length > 120) errors.description = 'Use at most 120 characters.';
  const numbers = {};
  for (const [key, max] of [['kcal', 5000], ['protein', 500], ['carbs', 1000], ['fat', 500]]) {
    const raw = String(form[key] ?? '').trim();
    if (raw === '' && key !== 'kcal') { numbers[key] = 0; continue; }
    const value = Number(raw);
    if (raw === '' || !Number.isInteger(value) || value < 0 || value > max)
      errors[key] = `Enter a whole number from 0 to ${max}.`;
    else numbers[key] = value;
  }
  return Object.keys(errors).length ? { errors } : { value: { description, ...numbers } };
}

export const PORTIONS = [0.5, 0.75, 1, 1.25, 1.5];
export const CONFIDENCE_TEXT = {
  high: 'The AI is quite sure.',
  medium: 'Rough estimate: check the portion.',
  low: 'Uncertain: please check the numbers.',
};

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
  const name = (estimate.dish || 'Meal from photo').slice(0, 120);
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
