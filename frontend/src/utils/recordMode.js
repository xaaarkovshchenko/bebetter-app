// Welcher Rekord auf der Bestleistungen-Seite groß angezeigt wird.
// 'e1rm':   bester Satz nach Gewicht × (1 + Wiederholungen ÷ 30) (Epley), wie die Trainingslogik
// 'weight': schwerster Satz (gleiches Gewicht: mehr Wiederholungen)
// Umstellen: nur diese Konstante ändern.
export const RECORD_MODE = 'e1rm';

export const RECORD_MODE_TEXT = {
  e1rm: 'Your best set per exercise, rated by weight × (1 + reps ÷ 30). Bodyweight exercises: most repetitions.',
  weight: 'Your heaviest set per exercise. Bodyweight exercises: most repetitions.',
};

export function headlineRecord(record, mode = RECORD_MODE) {
  if (mode === 'weight') return record.heaviest ?? record.best;
  return record.best;
}

// Zweiter Rekord, nur wenn er vom großen abweicht
export function otherRecord(record, mode = RECORD_MODE) {
  const main = headlineRecord(record, mode);
  const other = mode === 'weight' ? record.best : record.heaviest;
  if (!other || !main) return null;
  if (Number(other.weight) === Number(main.weight) && other.reps === main.reps) return null;
  return { label: mode === 'weight' ? 'Best set' : 'Heaviest', result: other };
}
