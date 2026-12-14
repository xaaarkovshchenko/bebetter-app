// Eingabe nach einer Übung: nur Gewicht und erreichte Wiederholungen.
// „Ziel erreicht“ leitet der Server aus den Wiederholungen ab (keine Häkchen).
// Werte unter oder über dem Ziel sind erlaubt (z. B. 6 Wiederholungen bei Ziel 10).

export const REPS_MIN = 1;
export const REPS_MAX = 200;
export const WEIGHT_MAX = 500;

/** Prüft die Formularwerte. Liefert ein Objekt Feld → Meldung (leer = gültig). */
export function resultErrors(form, exercise) {
  const errors = {};
  const repsText = String(form.reps ?? '').trim();
  if (!/^\d+$/.test(repsText)) {
    errors.reps = 'Please enter your repetitions.';
  } else {
    const reps = Number(repsText);
    if (reps < REPS_MIN || reps > REPS_MAX) errors.reps = 'Allowed are 1 to 200 repetitions.';
  }
  if (!exercise.bodyweight) {
    const weightText = String(form.weight ?? '').trim().replace(',', '.');
    if (!/^\d+(\.\d{1,2})?$/.test(weightText)) {
      errors.weight = 'Please enter the weight of this set (max. two decimals).';
    } else if (Number(weightText) > WEIGHT_MAX) {
      errors.weight = 'Allowed are 0 to 500 kg.';
    }
  }
  return errors;
}

/** Body für POST /marks mit Ergebnis. */
export function resultPayload(sessionId, exercise, form) {
  const body = {
    sessionId,
    planExerciseId: exercise.planExerciseId,
    done: true,
    reps: Number(String(form.reps).trim()),
  };
  if (!exercise.bodyweight) body.weight = Number(String(form.weight).trim().replace(',', '.'));
  return body;
}

/** Body für POST /marks nur mit geschafft / nicht geschafft (ohne Istwerte). */
export function markPayload(sessionId, exercise, done) {
  if (typeof done !== 'boolean') throw new Error('Please choose done or not done.');
  return { sessionId, planExerciseId: exercise.planExerciseId, done };
}

/** Startwerte des Formulars: gespeichertes Ergebnis oder die Vorgabe. */
export function initialResultForm(exercise) {
  const r = exercise.result;
  return {
    weight: r?.weight ?? exercise.weight ?? '',
    reps: r?.reps ?? exercise.repTarget ?? '',
  };
}

/** Schrittweite der −/+ Knöpfe: pro Hand 1 kg, sonst 2,5 kg (übliche Scheiben). */
export function weightStep(loadType) {
  return loadType === 'PER_HAND' ? 1 : 2.5;
}

/** Wert um step ändern, nie unter 0; leere oder ungültige Eingabe startet bei 0. */
export function stepValue(value, step, decimals = false) {
  const current = Number(String(value ?? '').trim().replace(',', '.'));
  const base = Number.isFinite(current) ? current : 0;
  const next = Math.max(0, Math.round((base + step) * 100) / 100);
  return String(decimals ? next : Math.round(next));
}
