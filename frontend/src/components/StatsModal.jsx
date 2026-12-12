import { useEffect, useRef, useState } from 'react';
import { Flame, TrendingUp, Trophy, X } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { loadExerciseHistory } from '../api/plan.js';
import { resultText, shortDate } from '../utils/planSummary.js';
import { historyStats } from '../utils/exerciseStats.js';

const RANGES = [4, 8, 12];
const fmt = n => Math.round(Number(n) || 0).toLocaleString('en-US');

// Verlauf als Linie; x nach Datum, y vom kleinsten bis größten Wert mit etwas Luft
function HistoryChart({ points, unit }) {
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
      aria-label={`Progress: ${points.map(p => `${shortDate(p.date)} ${p.value} ${unit}`).join(', ')}`}>
      {[0.25, 0.5, 0.75].map(f => (
        <line key={f} className="chart-grid" x1="0" x2={W} y1={T + (H - T - B) * f} y2={T + (H - T - B) * f} />
      ))}
      <path className="chart-line" style={{ '--tone': 'var(--color-accent)' }} d={path} />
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

// Fenster hinter dem Diagramm-Knopf einer Übungskarte
export default function StatsModal({ exercise, today, close }) {
  const dialog = useRef(null);
  const { authorized } = useAuth();
  const [weeks, setWeeks] = useState(8);
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    const el = dialog.current;
    const opener = document.activeElement;
    if (!el.open) el.showModal();
    return () => {
      if (el.open) el.close();
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
    };
  }, []);

  useEffect(() => {
    let active = true;
    loadExerciseHistory(authorized, exercise.exerciseId, 12)
      .then(d => { if (active) setData(d); })
      .catch(e => { if (active) setError(e.message); });
    return () => { active = false; };
  }, [authorized, exercise.exerciseId]);

  const loadType = data?.loadType ?? exercise.loadType;
  const weighted = loadType === 'TOTAL' || loadType === 'PER_HAND';
  const unit = weighted ? 'kg' : 'reps';
  const stats = data ? historyStats(data.points, today, weeks) : null;
  const recent = stats ? [...stats.points].reverse().slice(0, 5) : [];

  return (
    <dialog ref={dialog} className="exercise-modal stats-modal" onCancel={close} aria-labelledby="stats-title">
      <div className="modal-head">
        <div>
          <h2 id="stats-title">{exercise.name || 'Exercise'}</h2>
          <p className="stats-sub">Your progress</p>
        </div>
        <button type="button" className="icon-button" onClick={close} aria-label="Close">
          <X size={20} aria-hidden="true" />
        </button>
      </div>

      <div className="stats-body">
        <div className="muscle-chips" role="group" aria-label="Time range">
          {RANGES.map(w => (
            <button key={w} type="button" className={`muscle-chip${w === weeks ? ' is-active' : ''}`}
              aria-pressed={w === weeks} onClick={() => setWeeks(w)}>{w}W</button>
          ))}
        </div>

        {!data && !error && <p className="dash-empty">Loading...</p>}
        {error && <p role="alert" className="dash-empty">{error}</p>}

        {stats && (
          <>
            {stats.points.length === 0
              ? <p className="dash-empty">No results in the last {weeks} weeks yet. Save a result to start your history.</p>
              : <HistoryChart points={stats.points} unit={unit} />}
            {stats.points.length > 0 && (
              <p className="chart-note">{weighted
                ? 'Best set per training, rated by weight × (1 + reps ÷ 30), in kg.'
                : 'Repetitions per training.'}</p>
            )}

            <ul className="stats-tiles">
              <li>
                <Trophy size={18} aria-hidden="true" />
                <span>Personal best</span>
                <strong>{data.best ? resultText(data.best, loadType) : '–'}</strong>
                {data.best?.date && <small>{shortDate(data.best.date)}</small>}
              </li>
              <li>
                <TrendingUp size={18} aria-hidden="true" />
                <span>Change ({weeks}W)</span>
                <strong className={stats.gain > 0 ? 'is-up' : undefined}>
                  {stats.gain == null ? '–' : `${stats.gain > 0 ? '+' : ''}${stats.gain} ${unit}`}
                </strong>
                {stats.gainPercent != null && <small>{stats.gainPercent > 0 ? '+' : ''}{stats.gainPercent} %</small>}
              </li>
              <li>
                <Flame size={18} aria-hidden="true" />
                <span>Burned ({weeks}W)</span>
                <strong>{stats.kcal == null ? '–' : `≈ ${fmt(stats.kcal)} kcal`}</strong>
                <small>estimate</small>
              </li>
            </ul>

            {recent.length > 0 && (
              <section className="stats-recent">
                <h3>Last sessions</h3>
                <ul>
                  {recent.map((p, i) => (
                    <li key={`${p.date}-${i}`}>
                      <span className="stats-date">{shortDate(p.date)}</span>
                      <span>{p.sets} × {resultText(p, loadType)}</span>
                      <span className="stats-kcal">{p.kcal == null ? '' : `≈ ${p.kcal} kcal`}</span>
                    </li>
                  ))}
                </ul>
              </section>
            )}
            <p className="chart-note">{data.trainings} {data.trainings === 1 ? 'training' : 'trainings'} in total.
              Calories are an estimate (MET × body weight × time), about ±20 %.</p>
          </>
        )}
      </div>
    </dialog>
  );
}
