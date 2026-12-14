import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Apple, ArrowRight, BicepsFlexed, CalendarDays, Camera, Check, ChevronRight, Circle, CircleCheck, Clock,
  Dumbbell, Flame, ImagePlus, List, Play, Target, Trash2, TrendingUp, Trophy, X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { usePlan } from '../context/PlanContext.jsx';
import { loadProfile } from '../api/profile.js';
import { loadProgress, loadRecords } from '../api/plan.js';
import { loadNutritionHistory, loadToday } from '../api/nutrition.js';
import ApiDownBanner from '../components/ApiDownBanner.jsx';
import PexelsPhoto from '../components/PexelsPhoto.jsx';
import PhotoSearch from '../components/PhotoSearch.jsx';
import { loadMotivationPhoto, saveMotivationPhoto } from '../utils/photos.js';
import {
  nextSession, resultText, shortDate, statusLabel, timing, weekDays, weekStats, weekdayName,
} from '../utils/planSummary.js';
import { MUSCLE_CATEGORIES } from '../utils/catalogFilter.js';
import nextImage from '../assets/dashboard-next.webp';
import backdropImage from '../assets/auth-hero.webp';
// KI-Log Nr. 13

const GOALS = { muscle_gain: 'Muscle gain', fat_loss: 'Fat loss', health: 'Health' };

const fmt = n => Math.round(Number(n) || 0).toLocaleString('en-US');
const exerciseCount = n => `${n} ${n === 1 ? 'exercise' : 'exercises'}`;

// Grobe Dauer aus dem Satzschema: etwa 2,5 Minuten je Satz (mit Pause) plus 1 Minute Umbau je Übung
export function estimateMinutes(session) {
  const exercises = session?.exercises ?? [];
  const sets = exercises.reduce((sum, e) => sum + (Number(e.sets) || 0), 0);
  if (!sets) return null;
  return Math.max(5, Math.round((sets * 2.5 + exercises.length) / 5) * 5);
}

// Lädt einen Endpunkt; Ergebnis { data, error, status } (status 0 = nicht erreichbar)
function useLoad(loader, deps) {
  const [state, setState] = useState({ data: null, error: null, status: null, loading: true });
  useEffect(() => {
    let active = true;
    setState(s => ({ ...s, loading: true }));
    loader()
      .then(data => { if (active) setState({ data, error: null, status: 200, loading: false }); })
      .catch(e => { if (active) setState({ data: null, error: e.message, status: e.status ?? 0, loading: false }); });
    return () => { active = false; };
  }, deps);
  return state;
}

/* ---------- kleine SVG-Diagramme ---------- */

// Schmale Bildschirme: Diagramme mit kleinerer Zeichenfläche, damit die Beschriftung lesbar bleibt
function useNarrow() {
  const query = '(max-width: 599px)';
  const [narrow, setNarrow] = useState(() => window.matchMedia?.(query).matches ?? false);
  useEffect(() => {
    const m = window.matchMedia?.(query);
    if (!m) return undefined;
    const update = () => setNarrow(m.matches);
    m.addEventListener('change', update);
    return () => m.removeEventListener('change', update);
  }, []);
  return narrow;
}

function Ring({ value, max, size = 120, stroke = 10, children, label }) {
  const r = (size - stroke) / 2;
  const c = 2 * Math.PI * r;
  const part = max > 0 ? Math.min(1, Math.max(0, value / max)) : 0;
  return (
    <div className="ring" style={{ width: size, height: size }} role="img" aria-label={label}>
      <svg viewBox={`0 0 ${size} ${size}`} width={size} height={size} aria-hidden="true">
        <circle className="ring-track" cx={size / 2} cy={size / 2} r={r} strokeWidth={stroke} />
        <circle className="ring-value" cx={size / 2} cy={size / 2} r={r} strokeWidth={stroke}
          strokeDasharray={`${part * c} ${c}`} transform={`rotate(-90 ${size / 2} ${size / 2})`} />
      </svg>
      <div className="ring-center">{children}</div>
    </div>
  );
}

function Bar({ value, max, tone }) {
  const part = max > 0 ? Math.min(100, Math.round((value / max) * 100)) : 0;
  return (
    <span className={`bar${tone ? ` bar--${tone}` : ''}`} aria-hidden="true">
      <span style={{ '--value': `${part}%` }} />
    </span>
  );
}

const LINE_TONES = ['#a3ff12', '#6fae16', '#9ba8b5'];

function niceRange(values) {
  let min = Math.min(...values);
  let max = Math.max(...values);
  if (min === max) { min -= 5; max += 5; }
  const pad = (max - min) * 0.15;
  const step = 10 ** Math.floor(Math.log10(Math.max(1, (max - min) / 2)));
  return [Math.max(0, Math.floor((min - pad) / step) * step), Math.ceil((max + pad) / step) * step];
}

function LineChart({ weeks, series }) {
  const narrow = useNarrow();
  const W = narrow ? 340 : 560, H = narrow ? 200 : 190, L = 40, R = 14, T = 12, B = 26;
  const values = series.flatMap(s => s.points.map(p => Number(p.value)));
  const [lo, hi] = niceRange(values);
  const x = i => L + (weeks.length === 1 ? 0 : (i * (W - L - R)) / (weeks.length - 1));
  const y = v => T + (H - T - B) * (1 - (v - lo) / (hi - lo || 1));
  const ticks = [lo, (lo + hi) / 2, hi];
  const every = Math.ceil(weeks.length / (narrow ? 4 : 8));
  return (
    <svg className="chart" viewBox={`0 0 ${W} ${H}`} role="img"
      aria-label={`Strength trend: ${series.map(s => s.name).join(', ')}`}>
      {ticks.map(t => (
        <g key={t}>
          <line className="chart-grid" x1={L} x2={W - R} y1={y(t)} y2={y(t)} />
          <text className="chart-label" x={L - 8} y={y(t) + 4} textAnchor="end">{fmt(t)}</text>
        </g>
      ))}
      {weeks.map((w, i) => (weeks.length - 1 - i) % every === 0 && (
        <text key={w} className="chart-label" x={x(i)} y={H - 6} textAnchor="middle">{shortDate(w)}</text>
      ))}
      {series.map((s, k) => {
        const pts = s.points
          .map(p => ({ i: weeks.indexOf(p.weekStart), v: Number(p.value) }))
          .filter(p => p.i >= 0);
        return (
          <g key={s.exerciseId} style={{ '--tone': LINE_TONES[k] }}>
            <polyline className="chart-line" points={pts.map(p => `${x(p.i)},${y(p.v)}`).join(' ')} />
            {pts.map(p => <circle key={p.i} className="chart-dot" cx={x(p.i)} cy={y(p.v)} r="4" />)}
          </g>
        );
      })}
    </svg>
  );
}

function CalorieBars({ days, target }) {
  const narrow = useNarrow();
  const W = narrow ? 340 : 420, H = 180, T = 22, B = 24;
  const max = Math.max(target || 0, ...days.map(d => d.eaten.kcal)) * 1.08 || 1;
  const slot = W / days.length;
  const bw = Math.min(30, slot * 0.5);
  const y = v => T + (H - T - B) * (1 - v / max);
  const short = v => (v >= 1000 ? `${(v / 1000).toFixed(1)}k` : String(v));
  return (
    <svg className="chart" viewBox={`0 0 ${W} ${H}`} role="img"
      aria-label={`Calories of the last ${days.length} days${target ? `, target ${fmt(target)} kcal` : ''}`}>
      <defs>
        <pattern id="over-target" width="6" height="6" patternUnits="userSpaceOnUse" patternTransform="rotate(45)">
          <rect width="6" height="6" className="bar-over-bg" />
          <line x1="0" y1="0" x2="0" y2="6" className="bar-over-line" strokeWidth="3" />
        </pattern>
      </defs>
      {days.map((d, i) => {
        const cx = slot * i + slot / 2;
        const kcal = d.eaten.kcal;
        const over = target && kcal > target;
        return (
          <g key={d.date}>
            {d.logged
              ? <rect className={`chart-bar${over ? ' chart-bar--over' : ''}`} x={cx - bw / 2} y={y(kcal)}
                  width={bw} height={H - B - y(kcal)} rx="4" />
              : <rect className="chart-bar chart-bar--empty" x={cx - bw / 2} y={H - B - 3} width={bw} height="3" rx="1.5" />}
            <text className="chart-label chart-label--value" x={cx} y={d.logged ? y(kcal) - 6 : H - B - 8}
              textAnchor="middle">{d.logged ? short(kcal) : '–'}</text>
            <text className="chart-label" x={cx} y={H - 6} textAnchor="middle">{weekdayName(d.date).slice(0, 3)}</text>
          </g>
        );
      })}
      {target > 0 && (
        <g>
          <line className="chart-target" x1="0" x2={W} y1={y(target)} y2={y(target)} />
          <text className="chart-label chart-label--target" x={W} y={y(target) - 6} textAnchor="end">{fmt(target)}</text>
        </g>
      )}
    </svg>
  );
}

/* ---------- Karten ---------- */

function CardTitle({ icon: Icon, children, action }) {
  return (
    <div className="card-title">
      <Icon size={20} aria-hidden="true" className={Icon === Dumbbell ? 'icon-dumbbell' : undefined} />
      <h2>{children}</h2>
      {action}
    </div>
  );
}

function Empty({ children }) {
  return <p className="dash-empty">{children}</p>;
}

function NextTraining({ plan, session }) {
  if (!session) {
    const sessions = plan.sessions ?? [];
    const allRecorded = sessions.length > 0
      && sessions.every(s => ['DONE', 'PARTIAL', 'FAILED'].includes(s.status));
    return (
      <section className="dash-card next-card" aria-labelledby="next-title">
        <img className="next-image" src={nextImage} alt="" />
        <div className="next-body">
          <CardTitle icon={Dumbbell}>Next training</CardTitle>
          <p id="next-title" className="next-session">{allRecorded ? 'All sessions are recorded' : 'No session to start'}</p>
          <p className="dash-muted">
            {allRecorded ? 'Every session of this week has a saved result.' : 'Open the training plan to see your sessions.'}
          </p>
          <Link className="link-button" to="/training">View training plan</Link>
        </div>
      </section>
    );
  }

  const when = timing(session, plan.today);
  const started = session.status === 'IN_PROGRESS';
  const minutes = estimateMinutes(session);
  let action = 'View session';
  if (session.available) action = started ? 'Continue training' : 'Start training';

  return (
    <section className="dash-card next-card" aria-labelledby="next-title">
      <img className="next-image" src={nextImage} alt="" />
      <div className="next-body">
        <CardTitle icon={Dumbbell}>Next training</CardTitle>
        <p id="next-title" className="next-session">Session {session.label}</p>
        <ul className="meta-list">
          <li><CalendarDays size={16} aria-hidden="true" />
            {when === 'today' ? 'Today' : `${weekdayName(session.date)}, ${shortDate(session.date)}`}</li>
          <li><List size={16} aria-hidden="true" />{exerciseCount(session.exercises.length)}</li>
          {minutes && <li><Clock size={16} aria-hidden="true" />~{minutes} min</li>}
        </ul>
        <ul className="next-exercises">
          {session.exercises.slice(0, 3).map(e => (
            <li key={e.planExerciseId} className={e.mark ? 'is-recorded' : undefined}>
              {e.mark ? <CircleCheck size={16} aria-hidden="true" /> : <Circle size={16} aria-hidden="true" />}
              <span>{e.name || `Exercise ${e.exerciseId}`}</span>
            </li>
          ))}
        </ul>
        <Link className={`link-button${session.available ? ' btn-primary' : ''}`} to={`/session/${session.sessionId}`}>
          {session.available && <Play size={16} aria-hidden="true" />}
          {action}
        </Link>
        {when === 'earlier' && <p className="dash-muted next-note">Still open. You can record it until Sunday.</p>}
        {session.carried && <p className="dash-muted next-note">Carried over from last week (nothing was recorded).</p>}
      </div>
    </section>
  );
}

const MACROS = [
  { key: 'proteinG', label: 'Protein' },
  { key: 'carbsG', label: 'Carbs' },
  { key: 'fatG', label: 'Fat', tone: 'muted' },
];

function NutritionToday({ state }) {
  const title = <CardTitle icon={Apple}>Nutrition today</CardTitle>;
  if (state.loading) {
    return <section className="dash-card nutrition-card" aria-busy="true">{title}<Empty>Loading...</Empty></section>;
  }
  if (!state.data) {
    // 0 = Ernährungsdienst nicht erreichbar, sonst meist noch nicht eingerichtet
    return (
      <section className="dash-card nutrition-card">
        {title}
        <Empty>{state.status === 0
          ? 'The nutrition service is not reachable right now.'
          : 'Set up your nutrition once to see calories and macros here.'}</Empty>
        <Link className="link-button btn-primary" to="/nutrition">
          <Camera size={16} aria-hidden="true" />{state.status === 0 ? 'Open nutrition' : 'Set up nutrition'}
        </Link>
      </section>
    );
  }

  const { targets, eaten, entries } = state.data;
  const goal = targets?.daily ?? {};
  const left = (goal.kcal ?? 0) - eaten.kcal;
  const photos = (entries ?? []).filter(e => e.image).slice(-3).reverse();
  return (
    <section className="dash-card nutrition-card" aria-labelledby="nutrition-title">
      <CardTitle icon={Apple}><span id="nutrition-title">Nutrition today</span></CardTitle>
      <div className="nutrition-grid">
        <div className="nutrition-ring">
          <Ring value={eaten.kcal} max={goal.kcal} size={132} stroke={11}
            label={`${fmt(eaten.kcal)} of ${fmt(goal.kcal)} kcal eaten`}>
            <strong>{fmt(Math.abs(left))}</strong>
            <span>{left >= 0 ? 'kcal left' : 'kcal over'}</span>
          </Ring>
          <p className="dash-muted">{fmt(eaten.kcal)} / {fmt(goal.kcal)} kcal</p>
        </div>
        <ul className="macro-list">
          {MACROS.map(m => (
            <li key={m.key}>
              <span className="macro-name">{m.label}</span>
              <span className="macro-value">{fmt(eaten[m.key])} / {fmt(goal[m.key])} g</span>
              <Bar value={eaten[m.key]} max={goal[m.key]} tone={m.tone} />
            </li>
          ))}
        </ul>
      </div>
      <div className="nutrition-actions">
        <Link className="link-button snap-button" to="/nutrition">
          <Camera size={16} aria-hidden="true" />Snap your meal
        </Link>
        {photos.length > 0 && (
          <ul className="meal-thumbs" aria-label="Meals logged today">
            {photos.map(e => <li key={e.id}><img src={e.image} alt={e.description} loading="lazy" /></li>)}
          </ul>
        )}
      </div>
    </section>
  );
}

function WeekCard({ plan, days, stats }) {
  return (
    <section className="dash-card week-card" aria-labelledby="week-title">
      <CardTitle icon={CalendarDays} action={<span className="card-aside">{shortDate(plan.weekStart)} – {shortDate(plan.weekEnd)}</span>}>
        <span id="week-title">This week</span>
      </CardTitle>
      <div className="week-body">
        <ol className="week-strip">
          {days.map(day => {
            const name = weekdayName(day.date);
            const label = day.session
              ? `${name} ${day.day}: Session ${day.session.label}, ${statusLabel(day.session.status)}`
              : `${name} ${day.day}: rest day`;
            const className = `day day--${day.state}${day.isToday ? ' day--today' : ''}`;
            const content = (
              <>
                <span className="day-name">{day.label}</span>
                <span className="day-num">{day.day}</span>
                <span className="day-session">{day.session ? day.session.label : ' '}</span>
                <span className="day-mark" aria-hidden="true">
                  {(day.state === 'done' || day.state === 'partial') && <Check size={13} strokeWidth={3} />}
                  {day.state === 'failed' && <X size={13} strokeWidth={3} />}
                </span>
              </>
            );
            return (
              <li key={day.date}>
                {day.session
                  ? <Link className={className} to={`/session/${day.session.sessionId}`}
                      aria-label={label} aria-current={day.isToday ? 'date' : undefined}>{content}</Link>
                  : <div className={className} role="img" aria-label={label}
                      aria-current={day.isToday ? 'date' : undefined}>{content}</div>}
              </li>
            );
          })}
        </ol>
        <div className="week-progress">
          <Ring value={stats.exercisesRecorded} max={stats.exercisesTotal} size={96} stroke={8}
            label={`${stats.exercisesRecorded} of ${stats.exercisesTotal} exercises recorded`}>
            <strong>{stats.exercisesRecorded}/{stats.exercisesTotal}</strong>
            <span>exercises</span>
          </Ring>
          <p className="dash-muted">{stats.sessionsCompleted} of {stats.sessionsTotal} sessions done</p>
        </div>
      </div>
    </section>
  );
}

function NewBests({ state, plan }) {
  const link = <Link className="card-link" to="/records">All bests <ArrowRight size={14} aria-hidden="true" /></Link>;
  const list = (state.data ?? [])
    .filter(r => r.best?.date && plan && r.best.date >= plan.weekStart && r.best.date <= plan.weekEnd)
    .sort((a, b) => b.best.date.localeCompare(a.best.date))
    .slice(0, 3);
  return (
    <section className="dash-card bests-card" aria-labelledby="bests-title">
      <CardTitle icon={Trophy}><span id="bests-title">New bests this week</span></CardTitle>
      {state.loading && <Empty>Loading...</Empty>}
      {!state.loading && state.error && <Empty>Your bests could not be loaded right now.</Empty>}
      {!state.loading && !state.error && list.length === 0 && (
        <Empty>No new best this week yet. Beat a previous result to see it here.</Empty>
      )}
      {list.length > 0 && (
        <ul className="bests-list">
          {list.map(r => (
            <li key={r.exerciseId}>
              <Trophy size={16} aria-hidden="true" />
              <span className="bests-name">{r.name ?? r.exerciseId}</span>
              <span className="bests-result">{resultText(r.best, r.loadType)}</span>
              <span className="bests-tag">{r.trainings > 1 ? 'New best' : 'First result'} · {weekdayName(r.best.date).slice(0, 3)}</span>
            </li>
          ))}
        </ul>
      )}
      <div className="card-foot">{link}</div>
    </section>
  );
}

const RANGES = [4, 8, 12];

function StrengthTrend({ state }) {
  const [range, setRange] = useState(8);
  const weeks = (state.data?.weeks ?? []).slice(-range).map(w => w.weekStart);
  const series = (state.data?.strength ?? [])
    .map(s => ({ ...s, points: s.points.filter(p => weeks.includes(p.weekStart)) }))
    .filter(s => s.points.length > 0);
  const picker = (
    <div className="range-picker" role="group" aria-label="Time range">
      {RANGES.map(r => (
        <button key={r} type="button" aria-pressed={range === r} onClick={() => setRange(r)}>{r}W</button>
      ))}
    </div>
  );
  return (
    <section className="dash-card strength-card" aria-labelledby="strength-title">
      <CardTitle icon={TrendingUp} action={series.length > 0 ? picker : null}><span id="strength-title">Strength trend</span></CardTitle>
      {state.loading && <Empty>Loading...</Empty>}
      {!state.loading && state.error && <Empty>Your strength trend is not available right now.</Empty>}
      {state.data && series.length === 0 && (
        <Empty>Your strength trend appears once you have recorded weights in two different weeks.</Empty>
      )}
      {series.length > 0 && (
        <div className="chart-wrap">
          <LineChart weeks={weeks} series={series} />
          <ul className="chart-legend">
            {series.map((s, k) => (
              <li key={s.exerciseId}><span style={{ background: LINE_TONES[k] }} />{s.name}</li>
            ))}
          </ul>
        </div>
      )}
      {series.length > 0 && <p className="chart-note">Best set per week, rated by weight × (1 + reps ÷ 30), in kg.</p>}
    </section>
  );
}

function CaloriesWeek({ state, today }) {
  const target = today.data?.targets?.daily?.kcal ?? 0;
  const days = state.data ?? [];
  const logged = days.some(d => d.logged);
  return (
    <section className="dash-card calories-card" aria-labelledby="calories-title">
      <CardTitle icon={Flame}><span id="calories-title">Calories – last 7 days</span></CardTitle>
      {state.loading && <Empty>Loading...</Empty>}
      {!state.loading && state.error && (
        <Empty>{state.status === 0 ? 'The nutrition service is not reachable right now.' : 'Your calorie history is not available right now.'}</Empty>
      )}
      {state.data && !logged && <Empty>Log your meals to see your calories of the last 7 days.</Empty>}
      {state.data && logged && <CalorieBars days={days} target={target} />}
      {state.data && logged && target > 0 && (
        <p className="chart-note">Dashed line: your daily target. Striped bars are above it.</p>
      )}
    </section>
  );
}

// Sätze je Muskelbereich in dieser Woche: eingetragen von geplant
function muscleSets(plan) {
  const rows = MUSCLE_CATEGORIES.filter(c => c.groups).map(c => ({ key: c.key, label: c.label, done: 0, planned: 0 }));
  for (const e of (plan?.sessions ?? []).flatMap(s => s.exercises ?? [])) {
    const row = rows.find(r => MUSCLE_CATEGORIES.find(c => c.key === r.key).groups.includes(e.targetMuscle));
    if (!row) continue;
    const sets = Number(e.sets) || 0;
    row.planned += sets;
    if (e.mark && !e.mark.automatic) row.done += sets;
  }
  return rows;
}

function MuscleGroups({ plan }) {
  const rows = muscleSets(plan);
  return (
    <section className="dash-card muscles-card" aria-labelledby="muscles-title">
      <CardTitle icon={BicepsFlexed}><span id="muscles-title">Sets per muscle group this week</span></CardTitle>
      <ul className="muscle-list">
        {rows.map(r => (
          <li key={r.key}>
            <span className="muscle-name">{r.label}</span>
            <Bar value={r.done} max={r.planned} />
            <span className="muscle-value">{r.planned ? `${r.done}/${r.planned}` : '–'}</span>
          </li>
        ))}
      </ul>
      <p className="chart-note">Recorded sets of the sets planned this week.</p>
    </section>
  );
}

function Consistency({ state }) {
  const weeks = (state.data?.weeks ?? []).slice(-8);
  const max = Math.max(1, ...weeks.map(w => Math.max(w.planned, w.trained)));
  const streak = state.data?.streak ?? 0;
  return (
    <section className="dash-card consistency-card" aria-labelledby="consistency-title">
      <CardTitle icon={Target}><span id="consistency-title">Consistency</span></CardTitle>
      {state.loading && <Empty>Loading...</Empty>}
      {!state.loading && state.error && <Empty>Your training history is not available right now.</Empty>}
      {state.data && (
        <div className="consistency-body">
          <ol className="week-bars" aria-label="Training days per week">
            {weeks.map(w => (
              <li key={w.weekStart} aria-label={`Week of ${shortDate(w.weekStart)}: ${w.trained} of ${w.planned} sessions`}>
                <span className="week-bar-track" style={{ '--track': `${(w.planned / max) * 100}%` }}>
                  <span className="week-bar" style={{ '--value': `${(Math.min(w.trained, max) / max) * 100}%` }} />
                </span>
                <span className="chart-label-html">{shortDate(w.weekStart)}</span>
              </li>
            ))}
          </ol>
          <div className={`streak${streak ? ' is-active' : ''}`}>
            <Flame size={28} aria-hidden="true" />
            <strong>{streak ? `${streak}-week streak` : 'No streak yet'}</strong>
            <span>{streak ? 'All sessions trained' : 'Train all sessions of a week'}</span>
          </div>
        </div>
      )}
      {state.data && <p className="chart-note">Training days per week (outline: planned sessions).</p>}
    </section>
  );
}

// Motivationsbild (Pexels): vom Nutzer gesucht und gewählt, im Browser gespeichert.
// Gesucht wird nur auf Knopfdruck; beim Öffnen der Startseite gibt es keinen Pexels-Aufruf.
function MotivationPhoto({ userId }) {
  const storage = typeof window === 'undefined' ? null : window.localStorage;
  const [photo, setPhoto] = useState(() => loadMotivationPhoto(storage, userId));
  const [picking, setPicking] = useState(false);

  useEffect(() => { setPhoto(loadMotivationPhoto(storage, userId)); }, [userId]);

  function choose(next) {
    setPhoto(saveMotivationPhoto(storage, userId, next));
    setPicking(false);
  }

  const toggle = (
    <button type="button" className="motivation-action" onClick={() => setPicking(p => !p)} aria-expanded={picking}>
      {picking ? <X size={16} aria-hidden="true" /> : <ImagePlus size={16} aria-hidden="true" />}
      {picking ? 'Close' : photo ? 'Change photo' : 'Choose photo'}
    </button>
  );

  return (
    <section className={`dash-card motivation-card${photo ? ' has-photo' : ''}`} aria-labelledby="motivation-title">
      {photo ? (
        <div className="motivation-hero">
          <PexelsPhoto photo={photo} size="large" className="motivation-photo" />
          <div className="motivation-top">
            <h2 id="motivation-title" className="motivation-label">My motivation</h2>
            <div className="motivation-actions">
              {toggle}
              <button type="button" className="motivation-action icon-only" onClick={() => choose(null)}
                aria-label="Remove photo"><Trash2 size={16} aria-hidden="true" /></button>
            </div>
          </div>
        </div>
      ) : (
        <div className="motivation-empty">
          <CardTitle icon={ImagePlus} action={toggle}><span id="motivation-title">Motivation photo</span></CardTitle>
          {!picking && <p className="dash-muted">Pick a photo that reminds you why you train. It stays on this device.</p>}
        </div>
      )}
      {picking && (
        <div className="motivation-picker">
          <PhotoSearch initialQuery="fitness motivation" orientation="landscape" perPage={9} onSelect={choose} />
        </div>
      )}
    </section>
  );
}

export default function HomePage() {
  const { user, authorized } = useAuth();
  const { plan, busy, error, refresh } = usePlan();
  const [goal, setGoal] = useState(null);
  const name = String(user?.name ?? '').trim();
  const reload = () => refresh().catch(() => {});

  useEffect(() => { if (!plan) refresh().catch(() => {}); }, [plan, refresh]);

  // Ziel aus dem Profil; bei Fehlern bleibt das Ziel-Chip weg
  useEffect(() => {
    let active = true;
    loadProfile(authorized)
      .then(data => { if (active) setGoal(GOALS[data?.training?.goal] ?? null); })
      .catch(() => {});
    return () => { active = false; };
  }, [user?.userId]);

  const records = useLoad(() => loadRecords(authorized), [user?.userId]);
  const progress = useLoad(() => loadProgress(authorized, 12), [user?.userId]);
  const nutrition = useLoad(() => loadToday(authorized), [user?.userId]);
  const history = useLoad(() => loadNutritionHistory(authorized, 7), [user?.userId]);

  const next = plan ? nextSession(plan) : null;
  const days = weekDays(plan);
  const stats = useMemo(() => weekStats(plan), [plan]);

  const status = [];
  if (plan && next) {
    const when = timing(next, plan.today);
    status.push(when === 'today' ? `Session ${next.label} today` : `Next: Session ${next.label}, ${weekdayName(next.date)}`);
  }
  if (nutrition.data?.targets?.daily) {
    const left = nutrition.data.targets.daily.kcal - nutrition.data.eaten.kcal;
    status.push(left >= 0 ? `${fmt(left)} kcal left` : `${fmt(-left)} kcal over`);
  }

  return (
    <div className="dashboard">
      <div className="dash-backdrop" aria-hidden="true"><img src={backdropImage} alt="" /></div>

      <header className="dash-header">
        <div>
          {plan && <p className="dash-date">{weekdayName(plan.today)}, {shortDate(plan.today)}</p>}
          <h1 className={`dash-title${name.length > 20 ? ' dash-title--long' : ''}`}>{name ? `Hello ${name},` : 'Hello,'}</h1>
          {status.length > 0 && (
            <p className="dash-sub"><Flame size={18} aria-hidden="true" />{status.join(' · ')}</p>
          )}
        </div>
        {goal && (
          <Link className="goal-pill" to="/profile">
            <Target size={18} aria-hidden="true" />Goal: {goal}<ChevronRight size={16} aria-hidden="true" />
          </Link>
        )}
      </header>

      {busy && !plan && <p role="status" className="dash-status">Loading training plan...</p>}
      <div className="dash-banner">
        <ApiDownBanner missing={plan && !plan.exerciseDataAvailable} error={error} busy={busy} retry={reload} />
      </div>

      <MotivationPhoto userId={user?.userId} />
      {plan && <NextTraining plan={plan} session={next} />}
      <NutritionToday state={nutrition} />
      {plan && <WeekCard plan={plan} days={days} stats={stats} />}
      <NewBests state={records} plan={plan} />
      <StrengthTrend state={progress} />
      <CaloriesWeek state={history} today={nutrition} />
      {plan && <MuscleGroups plan={plan} />}
      <Consistency state={progress} />
    </div>
  );
}
