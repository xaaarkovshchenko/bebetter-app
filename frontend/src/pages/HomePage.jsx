import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Apple, ArrowRight, BicepsFlexed, CalendarDays, Camera, Check, ChevronRight, Circle, CircleCheck, Clock,
  Dumbbell, Flame, List, Play, Target, TrendingUp, Trophy, X,
} from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { formatNumber } from '../utils/locale.js';
import { useAuth } from '../context/AuthContext.jsx';
import { usePlan } from '../context/PlanContext.jsx';
import { loadProfile } from '../api/profile.js';
import { loadProgress, loadRecords, loadTrainingCalories } from '../api/plan.js';
import { assetUrl } from '../api/client.js';
import { loadNutritionHistory, loadToday } from '../api/nutrition.js';
import ApiDownBanner from '../components/ApiDownBanner.jsx';
import InfoTip from '../components/InfoTip.jsx';
import LevelSuggestion from '../components/LevelSuggestion.jsx';
import {
  nextSession, resultText, shortDate, statusLabel, timing, weekDays, weekStats, weekdayName, weekdayShort,
} from '../utils/planSummary.js';
import { MUSCLE_CATEGORIES } from '../utils/catalogFilter.js';
import { MuscleIcon } from '../components/MuscleChips.jsx';
import nextImage from '../assets/dashboard-next.webp';
import CountUp from '../components/CountUp.jsx';
// KI-Log Nr. 13

const GOALS = ['muscle_gain', 'fat_loss', 'health'];

const fmt = n => formatNumber(Math.round(Number(n) || 0));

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
  const { t } = useTranslation('home');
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
      aria-label={`${t('strength.title')}: ${series.map(s => s.name).join(', ')}`}>
      {ticks.map(tick => (
        <g key={tick}>
          <line className="chart-grid" x1={L} x2={W - R} y1={y(tick)} y2={y(tick)} />
          <text className="chart-label" x={L - 8} y={y(tick) + 4} textAnchor="end">{fmt(tick)}</text>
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
            <polyline className="chart-line" pathLength="1" points={pts.map(p => `${x(p.i)},${y(p.v)}`).join(' ')} />
            {pts.map(p => <circle key={p.i} className="chart-dot" cx={x(p.i)} cy={y(p.v)} r="4" />)}
          </g>
        );
      })}
    </svg>
  );
}

function CalorieBars({ days, target, burned = {} }) {
  const { t } = useTranslation('home');
  const narrow = useNarrow();
  const W = narrow ? 340 : 420, H = 180, T = 22, B = 24;
  const max = Math.max(target || 0, ...days.map(d => d.eaten.kcal), ...Object.values(burned)) * 1.08 || 1;
  const slot = W / days.length;
  const bw = Math.min(30, slot * 0.5);
  const fw = Math.max(5, bw * 0.3); // schmaler Balken für den Trainingsverbrauch
  const y = v => T + (H - T - B) * (1 - v / max);
  const short = v => (v >= 1000 ? `${formatNumber(v / 1000, { maximumFractionDigits: 1, minimumFractionDigits: 1 })}${t('thousand')}` : String(v));
  return (
    <svg className="chart" viewBox={`0 0 ${W} ${H}`} role="img"
      aria-label={`${t('calories.chartLabel', { count: days.length })}${target ? `, ${t('calories.target', { value: fmt(target) })}` : ''}`}>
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
            {burned[d.date] > 0 && (
              <rect className="chart-bar chart-bar--burned" x={cx + bw / 2 + 2} y={y(burned[d.date])}
                width={fw} height={H - B - y(burned[d.date])} rx="2">
                <title>{t('calories.burnedTitle', { value: fmt(burned[d.date]) })}</title>
              </rect>
            )}
            <text className="chart-label chart-label--value" x={cx} y={d.logged ? y(kcal) - 6 : H - B - 8}
              textAnchor="middle">{d.logged ? short(kcal) : '–'}</text>
            <text className="chart-label" x={cx} y={H - 6} textAnchor="middle">{weekdayShort(d.date)}</text>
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

function CardTitle({ icon: Icon, children, action, tip }) {
  return (
    <div className="card-title">
      <Icon size={20} aria-hidden="true" className={Icon === Dumbbell ? 'icon-dumbbell' : undefined} />
      <h2>{children}</h2>
      {tip}
      {action}
    </div>
  );
}

function Empty({ children }) {
  return <p className="dash-empty">{children}</p>;
}

function NextTraining({ plan, session }) {
  const { t } = useTranslation('home');
  if (!session) {
    const sessions = plan.sessions ?? [];
    const allRecorded = sessions.length > 0
      && sessions.every(s => ['DONE', 'PARTIAL', 'FAILED'].includes(s.status));
    return (
      <section className="dash-card next-card" aria-labelledby="next-title">
        <img className="next-image" src={nextImage} alt="" />
        <div className="next-body">
          <CardTitle icon={Dumbbell}>{t('next.title')}</CardTitle>
          <p id="next-title" className="next-session">{allRecorded ? t('next.allRecorded') : t('next.none')}</p>
          <p className="dash-muted">
            {allRecorded ? t('next.allRecordedText') : t('next.noneText')}
          </p>
          <Link className="link-button" to="/training">{t('next.viewPlan')}</Link>
        </div>
      </section>
    );
  }

  const when = timing(session, plan.today);
  const started = session.status === 'IN_PROGRESS';
  const minutes = estimateMinutes(session);
  let action = t('next.viewSession');
  if (session.available) action = started ? t('next.continue') : t('next.start');

  return (
    <section className="dash-card next-card" aria-labelledby="next-title">
      <img className="next-image" src={nextImage} alt="" />
      <div className="next-body">
        <CardTitle icon={Dumbbell}>{t('next.title')}</CardTitle>
        <p id="next-title" className="next-session">{t('training:session.title', { label: session.label })}</p>
        <ul className="meta-list">
          <li><CalendarDays size={16} aria-hidden="true" />
            {when === 'today' ? t('next.today') : `${weekdayName(session.date)}, ${shortDate(session.date)}`}</li>
          <li><List size={16} aria-hidden="true" />{t('next.exercises', { count: session.exercises.length })}</li>
          {minutes && <li><Clock size={16} aria-hidden="true" />{t('next.minutes', { count: minutes })}</li>}
        </ul>
        <ul className="next-exercises">
          {session.exercises.slice(0, 3).map(e => (
            <li key={e.planExerciseId} className={e.mark ? 'is-recorded' : undefined}>
              {e.mark ? <CircleCheck size={16} aria-hidden="true" /> : <Circle size={16} aria-hidden="true" />}
              <span>{e.name || t('training:exercise.fallbackName', { id: e.exerciseId })}</span>
            </li>
          ))}
        </ul>
        <Link className={`link-button${session.available ? ' btn-primary' : ''}`} to={`/session/${session.sessionId}`}>
          {session.available && <Play size={16} aria-hidden="true" />}
          {action}
        </Link>
        {when === 'earlier' && <p className="dash-muted next-note">{t('next.stillOpen')}</p>}
        {session.carried && <p className="dash-muted next-note">{t('next.carried')}</p>}
      </div>
    </section>
  );
}

const MACROS = [
  { key: 'proteinG', label: 'protein' },
  { key: 'carbsG', label: 'carbs' },
  { key: 'fatG', label: 'fat', tone: 'muted' },
];

function NutritionToday({ state }) {
  const { t } = useTranslation('home');
  const title = <CardTitle icon={Apple}>{t('nutrition.title')}</CardTitle>;
  if (state.loading) {
    return <section className="dash-card nutrition-card" aria-busy="true">{title}<Empty>{t('common:loading')}</Empty></section>;
  }
  if (!state.data) {
    // 0 = Ernährungsdienst nicht erreichbar, sonst meist noch nicht eingerichtet
    return (
      <section className="dash-card nutrition-card">
        {title}
        <Empty>{state.status === 0
          ? t('nutrition.unreachable')
          : t('nutrition.setup')}</Empty>
        <Link className="link-button btn-primary" to="/nutrition">
          <Camera size={16} aria-hidden="true" />{state.status === 0 ? t('nutrition.open') : t('nutrition.setupButton')}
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
      <CardTitle icon={Apple}><span id="nutrition-title">{t('nutrition.title')}</span></CardTitle>
      <div className="nutrition-grid">
        <div className="nutrition-ring">
          <Ring value={eaten.kcal} max={goal.kcal} size={132} stroke={11}
            label={t('nutrition.ringLabel', { eaten: fmt(eaten.kcal), goal: fmt(goal.kcal) })}>
            <strong><CountUp value={Math.abs(left)} format={fmt} /></strong>
            <span>{left >= 0 ? t('nutrition.left') : t('nutrition.over')}</span>
          </Ring>
          <p className="dash-muted">{fmt(eaten.kcal)} / {fmt(goal.kcal)} {t('common:kcal')}</p>
        </div>
        <ul className="macro-list">
          {MACROS.map(m => (
            <li key={m.key}>
              <span className="macro-name">{t(`macro.${m.label}`)}</span>
              <span className="macro-value">{fmt(eaten[m.key])} / {fmt(goal[m.key])} {t('common:gram')}</span>
              <Bar value={eaten[m.key]} max={goal[m.key]} tone={m.tone} />
            </li>
          ))}
        </ul>
      </div>
      <div className="nutrition-actions">
        <Link className="link-button snap-button" to="/nutrition">
          <Camera size={16} aria-hidden="true" />{t('nutrition.snap')}
        </Link>
        {photos.length > 0 && (
          <ul className="meal-thumbs" aria-label={t('nutrition.mealsToday')}>
            {photos.map(e => <li key={e.id}><img src={assetUrl(e.image)} alt={e.description} loading="lazy" /></li>)}
          </ul>
        )}
      </div>
    </section>
  );
}

function WeekCard({ plan, days, stats, week }) {
  const { t } = useTranslation('home');
  // Trainings der Woche: gleiche Zählung wie Serie und Profil (Tage mit mindestens einem Ergebnis);
  // solange der Verlauf nicht geladen ist, die Zahlen aus dem Plan
  const sessions = week ? { done: Math.min(week.trained, week.planned), total: week.planned }
    : { done: stats.sessionsCompleted, total: stats.sessionsTotal };
  return (
    <section className="dash-card week-card" aria-labelledby="week-title">
      <CardTitle icon={CalendarDays} action={<span className="card-aside">{shortDate(plan.weekStart)} – {shortDate(plan.weekEnd)}</span>}>
        <span id="week-title">{t('week.title')}</span>
      </CardTitle>
      <div className="week-body">
        <ol className="week-strip">
          {days.map(day => {
            const name = weekdayName(day.date);
            const label = day.session
              ? `${name} ${day.day}: ${t('training:session.title', { label: day.session.label })}, ${statusLabel(day.session.status)}`
              : `${name} ${day.day}: ${t('week.rest')}`;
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
            label={t('week.ringLabel', { done: stats.exercisesRecorded, total: stats.exercisesTotal })}>
            <strong>{stats.exercisesRecorded}/{stats.exercisesTotal}</strong>
            <span>{t('week.exercisesWord')}</span>
          </Ring>
          <p className="dash-muted">{t('week.sessionsDone', sessions)}</p>
        </div>
      </div>
    </section>
  );
}

function NewBests({ state, plan }) {
  const { t } = useTranslation('home');
  const link = <Link className="card-link" to="/records">{t('bests.all')} <ArrowRight size={14} aria-hidden="true" /></Link>;
  const list = (state.data ?? [])
    .filter(r => r.best?.date && plan && r.best.date >= plan.weekStart && r.best.date <= plan.weekEnd)
    .sort((a, b) => b.best.date.localeCompare(a.best.date))
    .slice(0, 3);
  return (
    <section className="dash-card bests-card" aria-labelledby="bests-title">
      <CardTitle icon={Trophy}><span id="bests-title">{t('bests.title')}</span></CardTitle>
      {state.loading && <Empty>{t('common:loading')}</Empty>}
      {!state.loading && state.error && <Empty>{t('bests.error')}</Empty>}
      {!state.loading && !state.error && list.length === 0 && (
        <Empty>{t('bests.empty')}</Empty>
      )}
      {list.length > 0 && (
        <ul className="bests-list">
          {list.map(r => (
            <li key={r.exerciseId}>
              <Trophy size={16} aria-hidden="true" />
              <span className="bests-name">{r.name ?? r.exerciseId}</span>
              <span className="bests-result">{resultText(r.best, r.loadType)}</span>
              <span className="bests-tag">{r.trainings > 1 ? t('bests.newBest') : t('bests.first')} · {weekdayShort(r.best.date)}</span>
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
  const { t } = useTranslation('home');
  const [range, setRange] = useState(8);
  const weeks = (state.data?.weeks ?? []).slice(-range).map(w => w.weekStart);
  const series = (state.data?.strength ?? [])
    .map(s => ({ ...s, points: s.points.filter(p => weeks.includes(p.weekStart)) }))
    .filter(s => s.points.length > 0);
  const picker = (
    <div className="range-picker" role="group" aria-label={t('training:progress.range')}>
      {RANGES.map(r => (
        <button key={r} type="button" aria-pressed={range === r} onClick={() => setRange(r)}>{t('training:progress.weeksShort', { count: r })}</button>
      ))}
    </div>
  );
  return (
    <section className="dash-card strength-card" aria-labelledby="strength-title">
      <CardTitle icon={TrendingUp} action={series.length > 0 ? picker : null}
        tip={series.length > 0 ? <InfoTip id="strength" firstOpen>{t('strength.note')}</InfoTip> : null}><span id="strength-title">{t('strength.title')}</span></CardTitle>
      {state.loading && <Empty>{t('common:loading')}</Empty>}
      {!state.loading && state.error && <Empty>{t('strength.error')}</Empty>}
      {state.data && series.length === 0 && (
        <Empty>{t('strength.empty')}</Empty>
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
    </section>
  );
}

function CaloriesWeek({ state, today, training }) {
  const { t } = useTranslation('home');
  const target = today.data?.targets?.daily?.kcal ?? 0;
  const days = state.data ?? [];
  const logged = days.some(d => d.logged);
  // Trainingsverbrauch (Schätzung) je Tag; null, wenn das Körpergewicht fehlt
  const burnedList = training.data ?? [];
  const burnKnown = burnedList.some(d => d.kcal != null);
  const burned = Object.fromEntries(burnedList.map(d => [d.date, d.kcal ?? 0]));
  const burnedTotal = burnedList.reduce((sum, d) => sum + (d.kcal ?? 0), 0);
  const eatenTotal = days.filter(d => d.logged).reduce((sum, d) => sum + d.eaten.kcal, 0);
  const calNote = state.data && logged
    ? `${target > 0 ? `${t('calories.noteTarget')} ` : ''}${burnKnown ? `${t('calories.noteBurned')} ` : ''}${t('calories.noteEstimate')}`
    : burnKnown ? t('calories.noteShort') : null;
  return (
    <section className="dash-card calories-card" aria-labelledby="calories-title">
      <CardTitle icon={Flame} tip={calNote ? <InfoTip id="calories">{calNote}</InfoTip> : null}><span id="calories-title">{t('calories.title')}</span></CardTitle>
      {state.loading && <Empty>{t('common:loading')}</Empty>}
      {!state.loading && state.error && (
        <Empty>{state.status === 0 ? t('nutrition.unreachable') : t('calories.error')}</Empty>
      )}
      {(state.data || burnKnown) && (
        <ul className="balance-tiles">
          <li>
            <span>{t('calories.eaten')}</span>
            <strong>{state.data && logged ? <CountUp value={eatenTotal} format={fmt} /> : '–'}</strong><small>{t('common:kcal')}</small>
          </li>
          <li className="is-burned">
            <span>{t('calories.burned')}</span>
            <strong>{burnKnown ? <>≈ <CountUp value={burnedTotal} format={fmt} /></> : '–'}</strong><small>{t('calories.estimate')}</small>
          </li>
          <li>
            <span>{t('calories.balance')}</span>
            <strong>{state.data && logged && burnKnown ? <>≈ <CountUp value={eatenTotal - burnedTotal} format={fmt} /></> : '–'}</strong><small>{t('common:kcal')}</small>
          </li>
        </ul>
      )}
      {state.data && !logged && <Empty>{t('calories.logMeals')}</Empty>}
      {state.data && logged && <CalorieBars days={days} target={target} burned={burnKnown ? burned : {}} />}
    </section>
  );
}

// Sätze je Muskelbereich in dieser Woche: eingetragen von geplant
function muscleSets(plan) {
  const rows = MUSCLE_CATEGORIES.filter(c => c.groups).map(c => ({ key: c.key, done: 0, planned: 0 }));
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
  const { t } = useTranslation('home');
  const rows = muscleSets(plan);
  return (
    <section className="dash-card muscles-card" aria-labelledby="muscles-title">
      <CardTitle icon={BicepsFlexed} tip={<InfoTip id="muscles">{t('muscles.note')}</InfoTip>}><span id="muscles-title">{t('muscles.title')}</span></CardTitle>
      <ul className="muscle-list">
        {rows.map(r => (
          <li key={r.key}>
            <span className="muscle-name"><MuscleIcon name={r.key} />{t(`common:category.${r.key}`)}</span>
            <Bar value={r.done} max={r.planned} />
            <span className="muscle-value">{r.planned ? `${r.done}/${r.planned}` : '–'}</span>
          </li>
        ))}
      </ul>
    </section>
  );
}

function Consistency({ state }) {
  const { t } = useTranslation('home');
  const weeks = (state.data?.weeks ?? []).slice(-8);
  const max = Math.max(1, ...weeks.map(w => Math.max(w.planned, w.trained)));
  const streak = state.data?.streak ?? 0;
  return (
    <section className="dash-card consistency-card" aria-labelledby="consistency-title">
      <CardTitle icon={Target} tip={state.data ? <InfoTip id="consistency">{t('consistency.chartNote')}</InfoTip> : null}><span id="consistency-title">{t('consistency.title')}</span></CardTitle>
      {state.loading && <Empty>{t('common:loading')}</Empty>}
      {!state.loading && state.error && <Empty>{t('consistency.error')}</Empty>}
      {state.data && (
        <div className="consistency-body">
          <ol className="week-bars" aria-label={t('consistency.note')}>
            {weeks.map(w => (
              <li key={w.weekStart} aria-label={t('consistency.weekLabel', { date: shortDate(w.weekStart), trained: w.trained, planned: w.planned })}>
                <span className="week-bar-track" style={{ '--track': `${(w.planned / max) * 100}%` }}>
                  <span className="week-bar" style={{ '--value': `${(Math.min(w.trained, max) / max) * 100}%` }} />
                </span>
                <span className="chart-label-html">{shortDate(w.weekStart)}</span>
              </li>
            ))}
          </ol>
          <div className={`streak${streak ? ' is-active' : ''}`}>
            <Flame size={28} aria-hidden="true" />
            <strong>{streak ? t('consistency.streak', { count: streak }) : t('consistency.noStreak')}</strong>
            <span>{streak ? t('consistency.all') : t('consistency.train')}</span>
          </div>
        </div>
      )}
    </section>
  );
}

export default function HomePage() {
  const { user, authorized } = useAuth();
  const { t } = useTranslation('home');
  const { plan, busy, error, refresh } = usePlan();
  const [goal, setGoal] = useState(null);
  const name = String(user?.name ?? '').trim();
  const reload = () => refresh().catch(() => {});

  useEffect(() => { if (!plan) refresh().catch(() => {}); }, [plan, refresh]);

  // Ziel aus dem Profil; bei Fehlern bleibt das Ziel-Chip weg
  useEffect(() => {
    let active = true;
    loadProfile(authorized)
      .then(data => { if (active) setGoal(GOALS.includes(data?.training?.goal) ? data.training.goal : null); })
      .catch(() => {});
    return () => { active = false; };
  }, [user?.userId]);

  const records = useLoad(() => loadRecords(authorized), [user?.userId]);
  const progress = useLoad(() => loadProgress(authorized, 12), [user?.userId]);
  const nutrition = useLoad(() => loadToday(authorized), [user?.userId]);
  const history = useLoad(() => loadNutritionHistory(authorized, 7), [user?.userId]);
  const training = useLoad(() => loadTrainingCalories(authorized, 7), [user?.userId, plan]);

  const next = plan ? nextSession(plan) : null;
  const days = weekDays(plan);
  const stats = useMemo(() => weekStats(plan), [plan]);

  const status = [];
  if (plan && next) {
    const when = timing(next, plan.today);
    status.push(when === 'today'
      ? t('status.today', { label: next.label })
      : t('status.next', { label: next.label, weekday: weekdayName(next.date) }));
  }
  if (nutrition.data?.targets?.daily) {
    const left = nutrition.data.targets.daily.kcal - nutrition.data.eaten.kcal;
    status.push(left >= 0 ? `${fmt(left)} ${t('nutrition.left')}` : `${fmt(-left)} ${t('nutrition.over')}`);
  }

  return (
    <div className="dashboard">
      <header className="dash-header">
        <div>
          {plan && <p className="dash-date">{weekdayName(plan.today)}, {shortDate(plan.today)}</p>}
          <h1 className={`dash-title${name.length > 20 ? ' dash-title--long' : ''}`}>{name ? t('hello', { name }) : t('helloAnon')}</h1>
          {status.length > 0 && (
            <p className="dash-sub"><Flame size={18} aria-hidden="true" />{status.join(' · ')}</p>
          )}
        </div>
        {goal && (
          <Link className="goal-pill" to="/profile">
            <Target size={18} aria-hidden="true" />{t('goal', { goal: t(`common:goal.${goal}`) })}<ChevronRight size={16} aria-hidden="true" />
          </Link>
        )}
      </header>

      {busy && !plan && <p role="status" className="dash-status">{t('training:plan.loading')}</p>}
      <div className="dash-banner">
        <ApiDownBanner missing={plan && !plan.exerciseDataAvailable} error={error} busy={busy} retry={reload} />
      </div>

      <LevelSuggestion />
      {plan && <NextTraining plan={plan} session={next} />}
      <NutritionToday state={nutrition} />
      {plan && <WeekCard plan={plan} days={days} stats={stats} week={progress.data?.weeks?.at(-1)} />}
      <NewBests state={records} plan={plan} />
      <StrengthTrend state={progress} />
      <CaloriesWeek state={history} today={nutrition} training={training} />
      {plan && <MuscleGroups plan={plan} />}
      <Consistency state={progress} />
    </div>
  );
}
