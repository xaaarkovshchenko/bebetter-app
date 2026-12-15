// Reine Hilfsfunktionen für das Dashboard. Sie rechnen nur mit den Daten aus
import i18n from '../i18n/index.js';
import { formatDate, formatNumber, unitLabel } from './locale.js';

const t = (key, options) => i18n.t(key, options);

const WEEKDAYS = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];

// Texte in der aktuellen Sprache (training.json: status.*)
export const STATUS_LABELS = {
  get OPEN() { return t('training:status.OPEN'); },
  get IN_PROGRESS() { return t('training:status.IN_PROGRESS'); },
  get DONE() { return t('training:status.DONE'); },
  get FAILED() { return t('training:status.FAILED'); },
  get PARTIAL() { return t('training:status.PARTIAL'); },
};

// Anzeigezustand pro Wochentag
const DAY_STATES = {
  OPEN: 'open',
  IN_PROGRESS: 'started',
  DONE: 'done',
  PARTIAL: 'partial',
  FAILED: 'failed',
};

// Mittags, damit Zeitzonen und Zeitumstellung das Datum nicht verschieben
const parseDate = iso => new Date(`${iso}T12:00:00`);

function isoOf(date) {
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}

export function addDays(iso, days) {
  const date = parseDate(iso);
  date.setDate(date.getDate() + days);
  return isoOf(date);
}

const weekdayCode = iso => WEEKDAYS[(parseDate(iso).getDay() + 6) % 7];

export function weekdayName(iso) {
  return t(`common:day.${weekdayCode(iso)}`);
}

export function weekdayShort(iso) {
  return t(`common:dayShort.${weekdayCode(iso)}`);
}

// Tag und Monat, z. B. 14/12 (Englisch) oder 14.12. (Deutsch)
export function shortDate(iso) {
  return formatDate(iso, { day: '2-digit', month: '2-digit' });
}

// Mit Jahr, z. B. 20/12/2026
export function fullDate(iso) {
  return formatDate(iso, { day: '2-digit', month: '2-digit', year: 'numeric' });
}

function sortedSessions(plan) {
  return [...(plan?.sessions ?? [])].sort((a, b) => a.date.localeCompare(b.date));
}

export function timing(session, today) {
  if (session.date === today) return 'today';
  return session.date < today ? 'earlier' : 'later';
}

const TIMING_RANK = { today: 0, earlier: 1, later: 2 };

export function nextSession(plan) {
  return sortedSessions(plan)
    .filter(s => s.status === 'OPEN' || s.status === 'IN_PROGRESS')
    .sort((a, b) => TIMING_RANK[timing(a, plan.today)] - TIMING_RANK[timing(b, plan.today)])[0]
    ?? null;
}

// Sieben Tage ab weekStart mit der Einheit des Tages, falls es eine gibt
export function weekDays(plan) {
  if (!plan) return [];
  const sessions = plan.sessions ?? [];
  return WEEKDAYS.map((code, i) => {
    const date = addDays(plan.weekStart, i);
    const session = sessions.find(s => s.date === date) ?? null;
    return {
      date,
      label: t(`common:dayShort.${code}`),
      day: Number(date.slice(8, 10)),
      isToday: date === plan.today,
      session,
      state: session ? (Object.hasOwn(DAY_STATES, session.status) ? DAY_STATES[session.status] : 'unknown') : 'none',
    };
  });
}

// Kennzahlen der Woche, ausschließlich aus Status und Markierungen des Plans.
// recorded: Ergebnis gespeichert .completed: als Done gespeichert.
export function weekStats(plan) {
  const sessions = plan?.sessions ?? [];
  const exercises = sessions.flatMap(s => s.exercises ?? []);
  const recorded = exercises.filter(e => e.mark).length;
  return {
    sessionsTotal: sessions.length,
    sessionsCompleted: sessions.filter(s => s.status === 'DONE').length,
    exercisesTotal: exercises.length,
    exercisesRecorded: recorded,
    exercisesCompleted: exercises.filter(e => e.mark?.done).length,
    recordedPercent: exercises.length ? Math.round((recorded / exercises.length) * 100) : 0,
  };
}

// Fortschritt einer Einheit: erfasst = Ergebnis gespeichert (Done oder Not done)
export function sessionProgress(session) {
  const exercises = session?.exercises ?? [];
  const recorded = exercises.filter(e => e.mark).length;
  return {
    total: exercises.length,
    recorded,
    percent: exercises.length ? Math.round((recorded / exercises.length) * 100) : 0,
  };
}

// Anzeigestatus einer Einheit.zeigen zusätzlich die Lage zum heutigen Datum
export function sessionState(session, today) {
  const status = session.status;
  if (!Object.hasOwn(STATUS_LABELS, status)) return { key: 'unknown', label: t('training:status.unknown') };
  if (status !== 'OPEN') return { key: DAY_STATES[status], label: STATUS_LABELS[status] };
  if (!today) return { key: 'open', label: STATUS_LABELS.OPEN };
  const when = timing(session, today);
  if (when === 'today') return { key: 'today', label: t('training:status.today') };
  if (when === 'later') return { key: 'planned', label: t('training:status.planned') };
  return { key: 'open', label: STATUS_LABELS.OPEN };
}

// Bearbeitbarkeit laut Backend. Gesperrte kommende Einheiten öffnen an ihrem Tag.
export function availability(session, today) {
  if (session.available) return { open: true, text: t('training:availability.openUntilSunday') };
  if (today && timing(session, today) === 'later') {
    return { open: false, text: t('training:availability.opensOn', { weekday: weekdayName(session.date), date: shortDate(session.date) }) };
  }
  return { open: false, text: t('training:availability.closed') };
}

// Anzeige einer Übung in der Trainingsübersicht: Name, Satzschema und Zielgewicht.
// loadType (neu): TOTAL, PER_HAND, ASSISTED, BODYWEIGHT. Ohne loadType gilt die alte Regel
// (Kurzhantel = pro Hand).
export function loadText(weight, loadType, equipment) {
  const kg = Number(weight);
  if (loadType === 'BODYWEIGHT') return t('training:load.bodyweight');
  if (weight == null || !Number.isFinite(kg)) return '';
  const value = formatNumber(kg);
  if (loadType === 'PER_HAND') return t('training:load.perHand', { value });
  if (loadType === 'ASSISTED') return t('training:load.assistance', { value });
  if (!loadType && equipment === 'dumbbell') return t('training:load.perHand', { value });
  return `${value} ${unitLabel('kg')}`;
}

export function exerciseTarget(exercise) {
  const range = String(exercise.reps).replace('-', '–');
  const load = exercise.bodyweight
    ? t('training:load.bodyweight')
    : loadText(exercise.weight, exercise.loadType, exercise.equipment);
  return {
    name: exercise.name || t('training:exercise.fallbackName', { id: exercise.exerciseId }),
    scheme: exercise.repTarget
      ? `${exercise.sets} × ${exercise.repTarget} ${t('training:repsShort')}`
      : `${exercise.sets} × ${range}`,
    load,
  };
}

// Tatsächliche Leistung, z. B. "50 kg × 10" oder "12 reps"
export function resultText(result, loadType) {
  if (!result) return '';
  if (result.weight == null || loadType === 'BODYWEIGHT') return `${result.reps} ${t('training:repsShort')}`;
  const value = formatNumber(Number(result.weight));
  if (loadType === 'ASSISTED') return `${t('training:load.assistance', { value })} × ${result.reps}`;
  return `${value} ${unitLabel('kg')} × ${result.reps}`;
}

/** Alle einzeln eingetragenen Sätze („60 kg × 8 · 60 kg × 7“); ohne Sätze der beste Satz. */
export function setsText(result, loadType, sets = result?.sets) {
  if (!result) return '';
  if (!sets?.length) return resultText(result, loadType);
  return sets.map(s => resultText(s, loadType)).join(' · ');
}

const MUSCLE_CODES = ['quads', 'glutes_hamstrings', 'chest', 'back', 'shoulders', 'biceps', 'triceps', 'core'];

export function muscleGroupName(code) {
  return MUSCLE_CODES.includes(code) ? t(`common:muscle.${code}`) : (code || t('common:muscle.other'));
}

// Statustext für bekannte und unbekannte Statuswerte
export function statusLabel(status) {
  return Object.hasOwn(STATUS_LABELS, status)
    ? STATUS_LABELS[status]
    : t('training:status.unknown');
}

// KI-Log Nr. 27, 32
// Ergebnistext einer Übung (ohne Istwerte, nur geschafft / nicht geschafft)
export function markSummary(mark) {
    if (!mark) return { key: 'none', text: t('training:mark.none') };
    if (mark.automatic) return { key: 'automatic', text: t('training:mark.automatic') };
    return mark.done ? { key: 'done', text: t('training:status.DONE') } : { key: 'failed', text: t('training:status.FAILED') };
}