// Übungsstatistik: Vergleich mit dem letzten Mal, Zusammenfassung einer Einheit, Verlauf im Fenster.
// Kalorien kommen als Schätzung vom Server (MET-Formel) und werden hier nur addiert.

const WEIGHTED = new Set(['TOTAL', 'PER_HAND']);

// Vergleichswert eines Satzes: mit Gewicht wie überall Gewicht × (1 + Wdh ÷ 30),
// Körpergewicht: Wiederholungen. Unterstützte Übungen: weniger Unterstützung ist besser.
export function score(result, loadType) {
  if (!result) return null;
  const kg = Number(result.weight);
  const reps = Number(result.reps) || 0;
  if (WEIGHTED.has(loadType) && kg > 0) return kg * (1 + reps / 30);
  return reps;
}

// 'up' | 'same' | 'down' | null (ohne beide Werte)
export function trend(today, previous, loadType) {
  if (!today || !previous) return null;
  if (loadType === 'ASSISTED') {
    const a = Number(today.weight) || 0;
    const b = Number(previous.weight) || 0;
    if (a !== b) return a < b ? 'up' : 'down';
    return today.reps > previous.reps ? 'up' : today.reps < previous.reps ? 'down' : 'same';
  }
  const a = score(today, loadType);
  const b = score(previous, loadType);
  if (Math.abs(a - b) < 0.05) return 'same';
  return a > b ? 'up' : 'down';
}

const sameSet = (a, b) => Boolean(a && b) && Number(a.weight ?? 0) === Number(b.weight ?? 0)
  && a.reps === b.reps && a.date === b.date;

// Neue Bestleistung in diesem Training (nicht beim ersten Eintrag einer Übung)
export function isNewBest(exercise) {
  return Boolean(exercise.result && exercise.previous && sameSet(exercise.result, exercise.best));
}

// Bewegte Last: Sätze × Wdh. × Gewicht des eingetragenen Satzes (pro Hand zählt doppelt).
// Nur ein Satz wird gespeichert, deshalb ist das ein ungefährer Wert.
export function volume(exercise) {
  const r = exercise.result;
  if (!r || !WEIGHTED.has(exercise.loadType)) return 0;
  const kg = Number(r.weight) || 0;
  return (Number(exercise.sets) || 0) * r.reps * kg * (exercise.loadType === 'PER_HAND' ? 2 : 1);
}

export function sessionSummary(session) {
  const exercises = (session?.exercises ?? []).filter(e => e.result);
  const kcalKnown = exercises.some(e => e.kcal != null);
  return {
    exercises: exercises.length,
    sets: exercises.reduce((sum, e) => sum + (Number(e.sets) || 0), 0),
    volume: Math.round(exercises.reduce((sum, e) => sum + volume(e), 0)),
    newBests: exercises.filter(isNewBest).length,
    improved: exercises.filter(e => trend(e.result, e.previous, e.loadType) === 'up').length,
    kcal: kcalKnown ? exercises.reduce((sum, e) => sum + (e.kcal ?? 0), 0) : null,
  };
}

// Übung, die gerade dran ist: die erste ohne Eintrag in einer bearbeitbaren Einheit
export function currentExerciseId(session) {
  if (!session?.available) return null;
  return (session.exercises ?? []).find(e => !e.mark)?.planExerciseId ?? null;
}

// Verlauf im Fenster: Punkte der gewählten Wochen, Bestwert und Zuwachs im Zeitraum
export function historyStats(points, today, weeks) {
  const from = new Date(`${today}T12:00:00`);
  from.setDate(from.getDate() - weeks * 7);
  const iso = from.toISOString().slice(0, 10);
  const list = (points ?? []).filter(p => p.date >= iso);
  const values = list.map(p => Number(p.value));
  const first = values[0];
  const last = values[values.length - 1];
  const kcalKnown = list.some(p => p.kcal != null);
  return {
    points: list,
    top: values.length ? Math.max(...values) : null,
    gain: values.length >= 2 ? Math.round((last - first) * 10) / 10 : null,
    gainPercent: values.length >= 2 && first > 0 ? Math.round(((last - first) / first) * 100) : null,
    kcal: kcalKnown ? list.reduce((sum, p) => sum + (p.kcal ?? 0), 0) : null,
  };
}

// Nächste noch offene Übung nach dieser (danach von vorne); null, wenn alles eingetragen ist.
// Gebraucht für „Save & next exercise“ auf der Übungsseite.
export function nextOpenExercise(session, planExerciseId) {
  const list = session?.exercises ?? [];
  const at = list.findIndex(e => e.planExerciseId === planExerciseId);
  const order = [...list.slice(at + 1), ...list.slice(0, Math.max(at, 0))];
  return order.find(e => !e.mark && e.planExerciseId !== planExerciseId) ?? null;
}
