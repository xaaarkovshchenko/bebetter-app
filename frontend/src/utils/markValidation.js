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

// ---- Einzelne Sätze ----
// Der Nutzer trägt entweder nur den besten Satz ein oder jeden Satz einzeln (abhaken).
// Der Server bestimmt aus den Sätzen den besten Satz (wie bei Rekorden: Gewicht × (1 + Wdh ÷ 30))
// und schätzt die Kalorien aus genau diesen Sätzen.

export const SETS_MAX = 20;
export const SET_MODE_KEY = 'bebetter.setMode';

/** Eingabeart: gespeicherte Sätze → 'sets'; gespeichert nur bester Satz → 'best'; sonst zuletzt gewählte. */
export function initialSetMode(exercise, stored) {
  if (exercise.result) return exercise.result.sets?.length ? 'sets' : 'best';
  return stored === 'sets' ? 'sets' : 'best';
}

/**
 * Startzeilen: gespeicherte Sätze (abgehakt) oder so viele Sätze wie geplant, vorbelegt mit den
 * Sätzen vom letzten Mal (falls einzeln eingetragen) bzw. der Vorgabe (nicht abgehakt).
 */
export function initialSets(exercise) {
  const saved = exercise.result?.sets;
  if (saved?.length) {
    return saved.map(s => ({ weight: s.weight ?? '', reps: s.reps, done: true }));
  }
  const count = Math.max(1, Math.min(SETS_MAX, Number(exercise.sets) || 3));
  const previous = exercise.previous?.sets ?? [];
  return Array.from({ length: count }, (_, i) => {
    const p = previous[i];
    return {
      weight: exercise.weight ?? p?.weight ?? '',
      reps: exercise.repTarget ?? p?.reps ?? '',
      done: false,
    };
  });
}

/** Neue Zeile: Werte der letzten Zeile übernehmen. */
export function addSet(sets) {
  if (sets.length >= SETS_MAX) return sets;
  const last = sets[sets.length - 1];
  return [...sets, { weight: last?.weight ?? '', reps: last?.reps ?? '', done: false }];
}

/** Prüft die abgehakten Sätze. Liefert { index: Meldung } und ggf. { none: Meldung }. */
export function setErrors(sets, exercise) {
  const errors = {};
  const done = sets.filter(s => s.done);
  if (done.length === 0) errors.none = 'Please tick at least one set.';
  sets.forEach((s, i) => {
    if (!s.done) return;
    const found = resultErrors(s, exercise);
    const message = found.weight || found.reps;
    if (message) errors[i] = message;
  });
  return errors;
}

const toNumber = value => Number(String(value).trim().replace(',', '.'));

/** Body für POST /marks mit allen abgehakten Sätzen (bei Körpergewicht ohne Gewicht). */
export function setsPayload(sessionId, exercise, sets) {
  return {
    sessionId,
    planExerciseId: exercise.planExerciseId,
    done: true,
    sets: sets.filter(s => s.done).map(s => (exercise.bodyweight
      ? { reps: toNumber(s.reps) }
      : { weight: toNumber(s.weight), reps: toNumber(s.reps) })),
  };
}

/**
 * Bester der abgehakten Sätze nach derselben Regel wie der Server (bei Gleichstand der frühere):
 * Gewicht × (30 + Wdh); Körpergewicht: mehr Wdh.; Unterstützung: weniger Hilfe, dann mehr Wdh.
 */
export function bestSet(sets, loadType) {
  let best = null;
  for (const s of sets) {
    if (!s.done) continue;
    const weight = loadType === 'BODYWEIGHT' || s.weight === '' || s.weight == null ? null : toNumber(s.weight);
    const reps = toNumber(s.reps);
    if (!Number.isFinite(reps) || reps < 1 || (weight != null && !Number.isFinite(weight))) continue;
    const c = { weight, reps };
    if (!best) { best = c; continue; }
    if ((loadType === 'TOTAL' || loadType === 'PER_HAND') && c.weight != null && best.weight != null) {
      if (c.weight * (30 + c.reps) > best.weight * (30 + best.reps)) best = c;
    } else if (loadType === 'ASSISTED' && c.weight != null && best.weight != null) {
      if (c.weight < best.weight || (c.weight === best.weight && c.reps > best.reps)) best = c;
    } else if (c.reps > best.reps) {
      best = c;
    }
  }
  return best;
}
