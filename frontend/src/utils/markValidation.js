// Eingabe nach einer Übung: bestes Satzergebnis (Gewicht und Wiederholungen aus demselben Satz),
// „Vorgabe geschafft“ und „Obergrenze in allen Sätzen erreicht“.
// Werte außerhalb des Vorgabebereichs sind erlaubt (z. B. 6 Wiederholungen bei 8–12).

export const REPS_MIN = 1;
export const REPS_MAX = 200;
export const WEIGHT_MAX = 500;

/** Obere Grenze des Wiederholungsbereichs, z. B. "8-12" → 12. */
export function upperReps(range) {
  const parts = String(range ?? '').split('-').map(Number);
  return Number.isFinite(parts[1]) ? parts[1] : null;
}

/** Prüft die Formularwerte. Liefert ein Objekt Feld → Meldung (leer = gültig). */
export function resultErrors(form, exercise) {
  const errors = {};
  const repsText = String(form.reps ?? '').trim();
  if (!/^\d+$/.test(repsText)) {
    errors.reps = 'Please enter the repetitions of your best set.';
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
    done: Boolean(form.done),
    reps: Number(String(form.reps).trim()),
    allSetsTopRange: Boolean(form.allSets),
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
    done: r ? r.targetMet : (exercise.mark?.done ?? true),
    allSets: r?.allSetsTopRange ?? false,
  };
}
