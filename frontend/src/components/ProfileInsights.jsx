import { Link } from 'react-router-dom';
import { Apple, ArrowRight, BicepsFlexed, CalendarDays, Flame, Target, Trophy } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { formatDate, formatNumber } from '../utils/locale.js';
import { MUSCLE_CATEGORIES } from '../utils/catalogFilter.js';
import { MuscleIcon } from './MuscleChips.jsx';
import InfoTip from './InfoTip.jsx';
import CountUp from './CountUp.jsx';
// Profil-Kacheln: langfristige Sicht. Alle Zahlen kommen aus denselben Endpunkten wie Startseite und
// Rekorde (/records, /records/progress, /nutrition/history), nichts wird ein zweites Mal anders gerechnet.

const fmt = n => formatNumber(Math.round(Number(n) || 0));
const kg = n => formatNumber(Number(n), { maximumFractionDigits: 1 });
const dayMonth = iso => formatDate(iso, { day: 'numeric', month: 'short' });

function Title({ icon: Icon, children, aside, tip }) {
  return (
    <div className="card-title">
      <Icon size={20} aria-hidden="true" />
      <h2>{children}</h2>
      {tip}
      {aside}
    </div>
  );
}

function Card({ className, icon, title, aside, tip, state, children }) {
  const { t } = useTranslation('profile');
  return (
    <section className={`dash-card insight-card ${className}`}>
      <Title icon={icon} aside={aside} tip={tip}>{title}</Title>
      {state?.busy ? <p className="dash-empty">{t('common:loading')}</p> : children}
    </section>
  );
}

// Woche „voll“ = gleiche Regel wie die Serie auf der Startseite (trainierte Tage ≥ geplante Einheiten)
const isFull = w => w.planned > 0 && w.trained >= w.planned;

/* ---------- Rekorde: dieselben 3 Übungen wie „Kraftverlauf“ auf Start ---------- */

function Spark({ points }) {
  const W = 120, H = 36;
  const v = points.map(p => Number(p.value));
  const lo = Math.min(...v), hi = Math.max(...v);
  const x = i => (points.length === 1 ? W / 2 : 4 + (i * (W - 8)) / (points.length - 1));
  const y = n => 4 + (H - 8) * (1 - (hi === lo ? 0.5 : (n - lo) / (hi - lo)));
  return (
    <svg className="spark" viewBox={`0 0 ${W} ${H}`} width={W} height={H} aria-hidden="true">
      <polyline pathLength="1" points={v.map((n, i) => `${x(i)},${y(n)}`).join(' ')} />
      <circle cx={x(v.length - 1)} cy={y(v[v.length - 1])} r="3" />
    </svg>
  );
}

export function TopRecordsCard({ progress, records }) {
  const { t } = useTranslation('profile');
  const byId = new Map((records.data ?? []).map(r => [r.exerciseId, r]));
  const rows = (progress.data?.strength ?? []).map(s => ({ ...s, record: byId.get(s.exerciseId) })).filter(r => r.record?.best);
  return (
    <Card className="top-records-card" tip={<InfoTip id="insight-records">{t('insights.records.note')}</InfoTip>} icon={Trophy} title={t('insights.records.title')}
      aside={<Link className="card-link" to="/records">{t('insights.records.all')}<ArrowRight size={14} aria-hidden="true" /></Link>}
      state={{ busy: progress.busy || records.busy }}>
      {rows.length === 0 ? (
        <p className="dash-empty">{t('insights.records.empty')}</p>
      ) : (
        <ol className="top-records">
          {rows.map((r, i) => (
            <li key={r.exerciseId}>
              <span className="top-rank">{i + 1}</span>
              <span className="top-name">{r.name}
                <small>{t('insights.records.since', { date: dayMonth(r.record.best.date) })}</small></span>
              <Spark points={r.points} />
              <strong className="top-value">{kg(r.record.best.weight)} kg × {r.record.best.reps}</strong>
            </li>
          ))}
        </ol>
      )}
    </Card>
  );
}

/* ---------- Regelmäßigkeit: Kalender der letzten 12 Wochen + Serie ---------- */

export function ConsistencyCard({ progress, summary }) {
  const { t } = useTranslation('profile');
  const p = progress.data;
  const trained = new Set(p?.trainedDates ?? []);
  const today = p?.today;
  const weeks = p?.weeks ?? [];
  const days = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];
  const addDays = (iso, n) => { const d = new Date(`${iso}T12:00:00Z`); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10); };
  return (
    <Card className="calendar-card" tip={<InfoTip id="insight-consistency">{t('insights.consistency.note')}</InfoTip>} icon={CalendarDays} title={t('insights.consistency.title')}
      aside={<span className="card-aside">{t('insights.consistency.range')}</span>}
      state={{ busy: progress.busy || summary.busy }}>
      <div className="calendar-body">
        <div className="calendar" role="img" aria-label={t('insights.consistency.label', { count: trained.size })}>
          <span />
          {weeks.map((w, i) => <span key={w.weekStart} className="calendar-month">{i % 4 === 0 ? dayMonth(w.weekStart) : ''}</span>)}
          {days.map((d, row) => (
            <div key={d} className="calendar-row">
              <span className="calendar-day">{row % 2 === 0 ? t(`common:dayShort.${d}`) : ''}</span>
              {weeks.map(w => {
                const date = addDays(w.weekStart, row);
                const state = date > today ? 'future' : trained.has(date) ? 'on' : 'off';
                return <span key={date} className={`calendar-cell is-${state}${date === today ? ' is-today' : ''}`} />;
              })}
            </div>
          ))}
        </div>
        {trained.size === 0 && <p className="dash-empty calendar-empty">{t('insights.consistency.empty')}</p>}
        <ul className="streak-pair">
          <li className={p?.streak ? 'is-active' : ''}>
            <Flame size={22} aria-hidden="true" />
            <strong>{t('numbers.streakValue', { count: p?.streak ?? 0 })}</strong>
            <span>{t('insights.consistency.current')}</span>
          </li>
          <li>
            <Trophy size={20} aria-hidden="true" />
            <strong>{t('numbers.streakValue', { count: summary.data?.longestStreak ?? 0 })}</strong>
            <span>{t('numbers.longestStreak')}</span>
          </li>
          <li>
            <CalendarDays size={20} aria-hidden="true" />
            <strong><CountUp value={trained.size} format={fmt} /></strong>
            <span>{t('insights.consistency.days')}</span>
          </li>
        </ul>
      </div>
    </Card>
  );
}

/* ---------- Wochenziel: wie oft das Ziel erreicht wurde ---------- */

function Ring({ value, max, children, label }) {
  const size = 118, stroke = 11, r = (size - stroke) / 2, c = 2 * Math.PI * r;
  const part = max > 0 ? Math.min(1, value / max) : 0;
  return (
    <div className="ring goal-ring" style={{ width: size, height: size }} role="img" aria-label={label}>
      <svg viewBox={`0 0 ${size} ${size}`} width={size} height={size} aria-hidden="true">
        <circle className="ring-track" cx={size / 2} cy={size / 2} r={r} strokeWidth={stroke} />
        <circle className="ring-value" cx={size / 2} cy={size / 2} r={r} strokeWidth={stroke}
          strokeDasharray={`${part * c} ${c}`} transform={`rotate(-90 ${size / 2} ${size / 2})`} />
      </svg>
      <div className="ring-center">{children}</div>
    </div>
  );
}

export function WeekGoalCard({ progress }) {
  const { t } = useTranslation('profile');
  const weeks = progress.data?.weeks ?? [];
  const current = weeks[weeks.length - 1];
  // laufende Woche zählt erst, wenn sie voll ist (wie die Serie)
  const closed = weeks.filter((w, i) => w.planned > 0 && (i < weeks.length - 1 || isFull(w)));
  const reached = closed.filter(isFull).length;
  return (
    <Card className="goal-card" tip={<InfoTip id="insight-goal">{t('insights.goal.note')}</InfoTip>} icon={Target} title={t('insights.goal.title')} state={progress}>
      {closed.length === 0 ? <p className="dash-empty">{t('insights.goal.empty', { total: current?.planned ?? 0 })}</p> : (
      <div className="goal-body">
        <Ring value={reached} max={closed.length} label={t('insights.goal.ring', { done: reached, total: closed.length })}>
          <strong><CountUp value={reached} format={fmt} />/{closed.length}</strong><span>{t('insights.goal.weeks')}</span>
        </Ring>
        <div>
          <ol className="goal-dots" aria-hidden="true">
            {weeks.map((w, i) => (
              <li key={w.weekStart} className={i === weeks.length - 1 && !isFull(w) ? 'is-open'
                : w.planned === 0 ? 'is-none' : isFull(w) ? 'is-on' : 'is-off'} />
            ))}
          </ol>
          {current && (
            <p className="goal-now">{t('insights.goal.now', { done: Math.min(current.trained, current.planned), total: current.planned })}</p>
          )}
        </div>
      </div>)}
    </Card>
  );
}

/* ---------- Muskel-Balance: Sätze je Körperteil, 4 Wochen ---------- */

export function MuscleBalanceCard({ progress }) {
  const { t } = useTranslation('profile');
  const rows = MUSCLE_CATEGORIES.filter(c => c.groups).map(c => ({
    key: c.key, ...(progress.data?.muscleSets?.find(m => m.category === c.key) ?? { done: 0, planned: 0 }),
  }));
  const max = Math.max(1, ...rows.map(r => r.planned));
  return (
    <Card className="balance-card" tip={<InfoTip id="insight-balance" firstOpen>{t('insights.balance.note')}</InfoTip>} icon={BicepsFlexed} title={t('insights.balance.title')}
      aside={<span className="card-aside">{t('insights.balance.range')}</span>} state={progress}>
      {rows.every(r => r.done === 0) ? <p className="dash-empty">{t('insights.balance.empty')}</p> : (
      <ul className="balance-list">
        {rows.map(r => (
          <li key={r.key}>
            <span className="muscle-name"><MuscleIcon name={r.key} />{t(`common:category.${r.key}`)}</span>
            <span className="balance-track" style={{ '--planned': `${(r.planned / max) * 100}%` }}>
              <span style={{ '--value': `${(r.done / max) * 100}%` }} />
            </span>
            <span className="muscle-value">{r.planned ? `${r.done}/${r.planned}` : '–'}</span>
          </li>
        ))}
      </ul>)}
    </Card>
  );
}

/* ---------- Ernährung: Schnitt der letzten 30 Tage ---------- */

export function NutritionTrendCard({ history, today }) {
  const { t } = useTranslation('profile');
  const days = (history.data ?? []).filter(d => d.logged);
  const avg = k => (days.length ? days.reduce((s, d) => s + d.eaten[k], 0) / days.length : 0);
  const p = avg('proteinG'), c = avg('carbsG'), f = avg('fatG');
  const energy = p * 4 + c * 4 + f * 9 || 1;
  const parts = [['protein', p * 4], ['carbs', c * 4], ['fat', f * 9]];
  const goal = today.data?.targets?.daily?.kcal;
  const size = 118, stroke = 11, r = (size - stroke) / 2, circ = 2 * Math.PI * r;
  let offset = 0;
  return (
    <Card className="food-card" tip={<InfoTip id="insight-food">{t('insights.food.note')}</InfoTip>} icon={Apple} title={t('insights.food.title')}
      aside={<span className="card-aside">{t('insights.food.range')}</span>} state={{ busy: history.busy }}>
      {days.length === 0 ? (
        <p className="dash-empty">{t('insights.food.empty')}</p>
      ) : (
        <div className="food-body">
          <div className="ring food-ring" style={{ width: size, height: size }} role="img"
            aria-label={t('insights.food.ring', { kcal: fmt(avg('kcal')) })}>
            <svg viewBox={`0 0 ${size} ${size}`} width={size} height={size} aria-hidden="true">
              <circle className="ring-track" cx={size / 2} cy={size / 2} r={r} strokeWidth={stroke} />
              {parts.map(([k, e]) => {
                const len = (e / energy) * circ;
                const el = <circle key={k} className={`ring-part ring-part--${k}`} cx={size / 2} cy={size / 2} r={r}
                  strokeWidth={stroke} strokeDasharray={`${Math.max(0, len - 3)} ${circ}`} strokeDashoffset={-offset}
                  transform={`rotate(-90 ${size / 2} ${size / 2})`} />;
                offset += len;
                return el;
              })}
            </svg>
            <div className="ring-center"><strong><CountUp value={avg('kcal')} format={fmt} /></strong><span>{t('insights.food.avg')}</span></div>
          </div>
          <ul className="food-macros">
            {parts.map(([k, e]) => (
              <li key={k} className={`food-macro--${k}`}>
                <span>{t(`insights.food.${k}`)}</span>
                <strong><CountUp value={k === 'protein' ? p : k === 'carbs' ? c : f} format={fmt} /> g</strong>
                <small><CountUp value={(e / energy) * 100} format={Math.round} /> %</small>
              </li>
            ))}
          </ul>
        </div>
      )}
      {days.length > 0 && (
        <p className="dash-muted food-meta">
          {t('insights.food.logged', { count: days.length, total: history.data.length })}
          {goal ? ` · ${t('insights.food.goal', { kcal: fmt(goal) })}` : ''}
          {' · '}<Link className="card-link" to="/home">{t('insights.food.today')}<ArrowRight size={14} aria-hidden="true" /></Link>
        </p>
      )}
    </Card>
  );
}
