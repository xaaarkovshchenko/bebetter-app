import { useEffect, useState } from 'react';
import { Flame, TrendingUp, Trophy } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import Hint from './Hint.jsx';
import { tMessage } from '../i18n/index.js';
import { formatNumber, unitLabel } from '../utils/locale.js';
import { useAuth } from '../context/AuthContext.jsx';
import { loadExerciseHistory } from '../api/plan.js';
import { resultText, setsText, shortDate } from '../utils/planSummary.js';
import { historyStats } from '../utils/exerciseStats.js';
import CountUp from './CountUp.jsx';

const RANGES = [4, 8, 12];
const fmt = n => formatNumber(Math.round(Number(n) || 0));

// Verlauf als Linie; x nach Datum, y vom kleinsten bis größten Wert mit etwas Luft
function HistoryChart({ points, unit }) {
  const { t } = useTranslation('training');
  const W = 420, H = 170, L = 8, R = 8, T = 22, B = 24;
  if (points.length === 0) return null;
  const values = points.map(p => Number(p.value));
  let lo = Math.min(...values), hi = Math.max(...values);
  const pad = Math.max(1, (hi - lo) * 0.2);
  lo = Math.max(0, lo - pad); hi += pad;
  const times = points.map(p => new Date(`${p.date}T12:00:00`).getTime());
  const t0 = times[0], t1 = times[times.length - 1];
  const x = t => (t1 === t0 ? W / 2 : L + (W - L - R) * ((t - t0) / (t1 - t0)));
  const y = v => T + (H - T - B) * (1 - (v - lo) / (hi - lo));
  const path = points.map((p, i) => `${i ? 'L' : 'M'}${x(times[i]).toFixed(1)},${y(values[i]).toFixed(1)}`).join(' ');
  const top = Math.max(...values);
  return (
    <svg className="chart stats-chart" viewBox={`0 0 ${W} ${H}`} role="img"
      aria-label={`${t('exercise.progress')}: ${points.map(p => `${shortDate(p.date)} ${p.value} ${unit}`).join(', ')}`}>
      {[0.25, 0.5, 0.75].map(f => (
        <line key={f} className="chart-grid" x1="0" x2={W} y1={T + (H - T - B) * f} y2={T + (H - T - B) * f} />
      ))}
      <path className="chart-line" pathLength="1" style={{ '--tone': 'var(--color-accent)' }} d={path} />
      {points.map((p, i) => (
        <g key={`${p.date}-${i}`}>
          <circle className="chart-dot" style={{ '--tone': 'var(--color-accent)' }}
            cx={x(times[i])} cy={y(values[i])} r={values[i] === top ? 5 : 3.5} />
          {(i === points.length - 1 || values[i] === top) && (
            <text className="chart-label chart-label--value" x={x(times[i])} y={y(values[i]) - 10}
              textAnchor={i === points.length - 1 && points.length > 1 ? 'end' : 'middle'}>{p.value}</text>
          )}
        </g>
      ))}
      <text className="chart-label" x={L} y={H - 6}>{shortDate(points[0].date)}</text>
      {points.length > 1 && (
        <text className="chart-label" x={W - R} y={H - 6} textAnchor="end">{shortDate(points[points.length - 1].date)}</text>
      )}
    </svg>
  );
}

// Verlauf einer Übung auf der Übungsseite: Diagramm, Kacheln, letzte Trainings.
// Lädt den Verlauf selbst; fehlende Daten werden als „–“ bzw. Hinweis gezeigt.
export default function ExerciseProgress({ exercise, today }) {
  const { authorized } = useAuth();
  const { t } = useTranslation('training');
  const [weeks, setWeeks] = useState(8);
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  // einzeln eingetragene Sätze: auch bei gleichem besten Satz neu laden
  const setsKey = JSON.stringify(exercise.result?.sets ?? null);

  useEffect(() => {
    let active = true;
    setData(null);
    setError('');
    loadExerciseHistory(authorized, exercise.exerciseId, 12)
      .then(d => { if (active) setData(d); })
      .catch(e => { if (active) setError(e.message); });
    return () => { active = false; };
    // result: nach dem Speichern neu laden, damit der heutige Eintrag erscheint
  }, [authorized, exercise.exerciseId, exercise.result?.weight, exercise.result?.reps, setsKey]);

  const loadType = data?.loadType ?? exercise.loadType;
  const weighted = loadType === 'TOTAL' || loadType === 'PER_HAND';
  const unit = weighted ? unitLabel('kg') : t('repsShort');
  const stats = data ? historyStats(data.points, today, weeks) : null;
  const recent = stats ? [...stats.points].reverse().slice(0, 5) : [];

  return (
    <div className="stats-body">
      <div className="muscle-chips" role="group" aria-label={t('progress.range')}>
        {RANGES.map(w => (
          <button key={w} type="button" className={`muscle-chip${w === weeks ? ' is-active' : ''}`}
            aria-pressed={w === weeks} onClick={() => setWeeks(w)}>{t('progress.weeksShort', { count: w })}</button>
        ))}
      </div>

      {!data && !error && <p className="dash-empty">{t('common:loading')}</p>}
      {error && <p role="alert" className="dash-empty">{tMessage(error)}</p>}

      {stats && (
        <>
          {stats.points.length === 0
            ? <p className="ex-empty">{t('progress.empty', { count: weeks })}</p>
            : <HistoryChart points={stats.points} unit={unit} />}
          {stats.points.length > 0 && (
            <Hint className="chart-note">{weighted ? t('progress.noteWeighted') : t('progress.noteReps')}</Hint>
          )}

          <ul className="stats-tiles">
            <li>
              <TrendingUp size={18} aria-hidden="true" />
              <span>{t('progress.change', { weeks: t('progress.weeksShort', { count: weeks }) })}</span>
              <strong className={stats.gain > 0 ? 'is-up' : undefined}>
                {stats.gain == null ? '–' : <>{stats.gain > 0 ? '+' : ''}<CountUp value={stats.gain} format={n => formatNumber(n, { maximumFractionDigits: 1 })} /> {unit}</>}
              </strong>
              {stats.gainPercent != null && <small>{stats.gainPercent > 0 ? '+' : ''}{stats.gainPercent} %</small>}
            </li>
            <li>
              <Flame size={18} aria-hidden="true" />
              <span>{t('progress.burned', { weeks: t('progress.weeksShort', { count: weeks }) })}</span>
              <strong>{stats.kcal == null ? '–' : <>≈ <CountUp value={stats.kcal} format={fmt} /> {t('common:kcal')}</>}</strong>
              <small>{t('progress.estimate')}</small>
            </li>
            <li>
              <Trophy size={18} aria-hidden="true" />
              <span>{t('progress.trainings')}</span>
              <strong>{data.trainings == null ? '–' : <CountUp value={data.trainings} format={Math.round} />}</strong>
              <small>{t('progress.inTotal')}</small>
            </li>
          </ul>

          {recent.length > 0 && (
            <section className="stats-recent">
              <h3>{t('progress.last')}</h3>
              <ul>
                {recent.map((p, i) => (
                  <li key={`${p.date}-${i}`}>
                    <span className="stats-date">{shortDate(p.date)}</span>
                    {p.loggedSets?.length
                      ? <span className="stats-sets">{setsText(p, loadType, p.loggedSets)}</span>
                      : <span>{p.sets} × {resultText(p, loadType)}</span>}
                    <span className="stats-kcal">{p.kcal == null ? '' : `≈ ${p.kcal} ${t('common:kcal')}`}</span>
                  </li>
                ))}
              </ul>
            </section>
          )}
          <Hint className="chart-note">{t('progress.kcalNote')}</Hint>
        </>
      )}
    </div>
  );
}
