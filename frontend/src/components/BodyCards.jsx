import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Camera, ChevronRight, Palette, Plus, Scale, X } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { logWeight, saveGoalWeight, savePhoto } from '../api/body.js';
import { progressPhoto } from '../utils/photo.js';
import { formatWeight, fromUnit, toUnit } from '../utils/units.js';
import { RANGES, change, inRange, tone, toGoal } from '../utils/weightTrend.js';
import Hint from './Hint.jsx';
import { THEMES, applyDesign } from '../utils/themes.js';
import { updateSettings } from '../api/account.js';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { formatDate, formatNumber, unitLabel } from '../utils/locale.js';

export const shortDay = iso => formatDate(iso, { day: 'numeric', month: 'short' });

// Liniendiagramm des Körpergewichts, Ziel als gestrichelte Linie
function WeightChart({ points, goalWeight, units }) {
  const { t } = useTranslation('profile');
  const W = 520, H = 170, L = 40, R = 12, T = 14, B = 24;
  const values = points.map(p => toUnit(p.weight, units));
  const goal = toUnit(goalWeight, units);
  let lo = Math.min(...values, goal ?? Infinity);
  let hi = Math.max(...values, goal ?? -Infinity);
  const pad = Math.max(0.5, (hi - lo) * 0.15);
  lo -= pad; hi += pad;
  const times = points.map(p => new Date(`${p.date}T12:00:00`).getTime());
  const t0 = times[0], t1 = times.at(-1);
  const x = t => (t1 === t0 ? (L + W - R) / 2 : L + (W - L - R) * ((t - t0) / (t1 - t0)));
  const y = v => T + (H - T - B) * (1 - (v - lo) / (hi - lo));
  const ticks = [lo + pad, (lo + hi) / 2, hi - pad];
  const path = points.map((p, i) => `${i ? 'L' : 'M'}${x(times[i]).toFixed(1)},${y(values[i]).toFixed(1)}`).join(' ');
  const labelIdx = points.length <= 1 ? [0] : [0, Math.floor((points.length - 1) / 2), points.length - 1];
  return (
    <svg className="chart weight-chart" viewBox={`0 0 ${W} ${H}`} role="img"
      aria-label={`${t('weight.title')}: ${points.map(p => `${shortDay(p.date)} ${formatWeight(p.weight, units)}`).join(', ')}`}>
      {ticks.map(tick => (
        <g key={tick}>
          <line className="chart-grid" x1={L} x2={W} y1={y(tick)} y2={y(tick)} />
          <text className="chart-label" x={L - 8} y={y(tick) + 4} textAnchor="end">{formatNumber(Math.round(tick * 10) / 10)}</text>
        </g>
      ))}
      {goal != null && (
        <g>
          <line className="weight-goal-line" x1={L} x2={W} y1={y(goal)} y2={y(goal)} />
          <text className="chart-label" x={W - R} y={y(goal) - 6} textAnchor="end">{t('weight.goalShort', { value: formatNumber(goal) })}</text>
        </g>
      )}
      <path className="chart-line" style={{ '--tone': 'var(--color-accent)' }} d={path} />
      {points.map((p, i) => (
        <circle key={p.date} className="chart-dot" style={{ '--tone': 'var(--color-accent)' }}
          cx={x(times[i])} cy={y(values[i])} r={i === points.length - 1 ? 5 : 3.5} />
      ))}
      {[...new Set(labelIdx)].map(i => (
        <text key={i} className="chart-label" x={x(times[i])} y={H - 6}
          textAnchor={i === 0 ? 'start' : i === points.length - 1 ? 'end' : 'middle'}>{shortDay(points[i].date)}</text>
      ))}
    </svg>
  );
}

// Kleines Fenster: Gewicht für heute oder Zielgewicht eintragen
function WeightDialog({ mode, data, units, save, close }) {
  const { t } = useTranslation('profile');
  const dialog = useRef(null);
  const latest = data.entries.at(-1);
  const start = mode === 'goal' ? data.goalWeight : (latest?.date === data.today ? latest.weight : null);
  const [value, setValue] = useState(start == null ? '' : formatNumber(toUnit(start, units), { useGrouping: false }));
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    const el = dialog.current;
    const opener = document.activeElement;
    if (!el.open) el.showModal();
    return () => {
      if (el.open) el.close();
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
    };
  }, []);

  async function submit(e, clear = false) {
    e.preventDefault();
    const kg = clear ? null : fromUnit(value, units);
    if (!clear && (kg == null || kg < 30 || kg > 250)) {
      setError(units === 'lb' ? 'Please enter 66 to 551 lb.' : 'Please enter 30 to 250 kg.');   // englisch, übersetzt beim Anzeigen
      return;
    }
    setBusy(true);
    try { await save(kg); close(); } catch (err) {
      setError(Object.values(err.fields || {})[0] || err.message);
      setBusy(false);
    }
  }

  return (
    <dialog ref={dialog} className="exercise-modal weight-modal" onCancel={close} aria-labelledby="weight-title">
      <form onSubmit={submit} noValidate>
        <div className="modal-head">
          <h2 id="weight-title">{mode === 'goal' ? t('weight.goalWeight') : t('weight.log')}</h2>
          <button type="button" className="icon-button" onClick={close} aria-label={t('common:close')}><X size={20} aria-hidden="true" /></button>
        </div>
        <fieldset className="edit-body" disabled={busy}>
          <label>{mode === 'goal' ? t('weight.goalLabel', { units: units === 'lb' ? 'lb' : unitLabel('kg') }) : t('weight.todayLabel', { units: units === 'lb' ? 'lb' : unitLabel('kg') })}
            <input inputMode="decimal" autoFocus value={value} aria-invalid={Boolean(error)}
              onChange={e => { setValue(e.target.value); setError(''); }} /></label>
          {error && <p role="alert">{tMessage(error)}</p>}
          <p className="dash-muted">{mode === 'goal' ? t('weight.goalHint') : t('weight.logHint')}</p>
        </fieldset>
        <div className="modal-foot">
          {mode === 'goal' && data.goalWeight != null && (
            <button type="button" className="btn-secondary" onClick={e => submit(e, true)}>{t('weight.removeGoal')}</button>
          )}
          <button type="button" className="btn-secondary" onClick={close}>{t('common:cancel')}</button>
          <button type="submit" className="btn-primary">{busy ? t('common:saving') : t('common:save')}</button>
        </div>
      </form>
    </dialog>
  );
}

export function BodyWeightCard({ state, setData, units, profileWeight }) {
  const { authorized } = useAuth();
  const { t } = useTranslation('profile');
  const [range, setRange] = useState('8w');
  const [dialog, setDialog] = useState(null);
  const title = (
    <div className="card-title">
      <Scale size={20} aria-hidden="true" /><h2 id="weight-card-title">{t('weight.title')}</h2>
      {state.data?.entries.length > 0 && (
        <button type="button" className="btn-primary card-button" onClick={() => setDialog('log')}>
          <Plus size={16} aria-hidden="true" />{t('weight.log')}</button>
      )}
    </div>
  );
  if (state.busy) return <section className="dash-card weight-card" aria-busy="true">{title}<p className="dash-empty">{t('common:loading')}</p></section>;
  if (!state.data) return <section className="dash-card weight-card">{title}<p role="alert" className="dash-empty">{tMessage(state.error)}</p></section>;

  const data = state.data;
  const days = RANGES.find(r => r.key === range).days;
  const points = inRange(data.entries, data.today, days);
  const latest = data.entries.at(-1);
  const delta = change(points);
  const mood = tone(delta, data.goal);
  const left = toGoal(latest?.weight, data.goalWeight);
  const rangeLabel = t(`weight.rangeText.${range}`);
  const dialogs = dialog && (
    <WeightDialog mode={dialog} data={data} units={units} close={() => setDialog(null)}
      save={async kg => setData(dialog === 'goal' ? await saveGoalWeight(authorized, kg) : await logWeight(authorized, kg))} />
  );

  if (data.entries.length === 0) {
    return (
      <section className="dash-card weight-card" aria-labelledby="weight-card-title">
        {title}
        <div className="profile-empty">
          <strong>{t('weight.emptyTitle')}</strong>
          <p>{profileWeight != null ? `${t('weight.profileSays', { weight: formatWeight(profileWeight, units) })} ` : ''}
            {t('weight.emptyText')}</p>
          <div className="settings-row">
            <button type="button" className="btn-primary" onClick={() => setDialog('log')}>
              <Plus size={16} aria-hidden="true" />{t('weight.log')}</button>
            <button type="button" className="btn-secondary" onClick={() => setDialog('goal')}>
              {data.goalWeight != null ? t('weight.goalShort', { value: formatWeight(data.goalWeight, units) }) : t('weight.setGoal')}</button>
          </div>
        </div>
        {dialogs}
      </section>
    );
  }

  return (
    <section className="dash-card weight-card" aria-labelledby="weight-card-title">
      {title}
      <div className="weight-summary">
        <p><strong>{formatWeight(latest.weight, units)}</strong>
          <span>{latest.date === data.today ? t('weight.today') : shortDay(latest.date)}</span></p>
        {delta != null && (
          <p className={`weight-delta is-${mood}`}>{delta > 0 ? '+' : delta < 0 ? '−' : '±'}
            {formatWeight(Math.abs(delta), units)} {rangeLabel}</p>
        )}
        <button type="button" className="weight-goal" onClick={() => setDialog('goal')}>
          {data.goalWeight != null
            ? `${t('weight.goalShort', { value: formatWeight(data.goalWeight, units) })} · ${left
              ? t('weight.toGo', { value: formatWeight(left, units) }) : t('weight.reached')}`
            : t('weight.setGoalOptional')}
        </button>
      </div>
      {points.length > 0
        ? <WeightChart points={points} goalWeight={data.goalWeight} units={units} />
        : <p className="dash-empty">{t('weight.noEntries')}</p>}
      <div className="muscle-chips" role="group" aria-label={t('weight.range')}>
        {RANGES.map(r => (
          <button key={r.key} type="button" className={`sort-chip${r.key === range ? ' is-active' : ''}`}
            aria-pressed={r.key === range} onClick={() => setRange(r.key)}>{t(`weight.rangeChip.${r.key}`)}</button>
        ))}
      </div>
      {delta != null && data.goal !== 'health' && (
        <Hint className="chart-note">{t(`weight.colorNote.${mood}`, { goal: t(`weight.goalName.${data.goal}`) })}</Hint>
      )}
      {dialogs}
    </section>
  );
}

/** Foto für heute wählen, verkleinern und speichern (ersetzt ein Foto von heute). */
export function usePhotoUpload(setData) {
  const { authorized } = useAuth();
  const input = useRef(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function pick(e) {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setBusy(true);
    setError('');
    try {
      const photo = await progressPhoto(file);
      if (!photo) throw new Error('This photo could not be read. Please choose a JPG or PNG.');   // übersetzt beim Anzeigen
      setData(await savePhoto(authorized, photo));
    } catch (err) {
      setError(Object.values(err.fields || {})[0] || err.message);
    } finally { setBusy(false); }
  }
  const field = <input ref={input} type="file" accept="image/*" hidden style={{ display: 'none' }} onChange={pick} />;
  return { open: () => input.current?.click(), field, busy, error };
}

export function ProgressPhotosCard({ state, setData }) {
  const { t } = useTranslation('profile');
  const upload = usePhotoUpload(setData);
  const data = state.data;
  const hasToday = data?.photos[0]?.date === data?.today;
  const button = (
    <button type="button" className="btn-primary card-button" disabled={upload.busy} onClick={upload.open}>
      <Camera size={16} aria-hidden="true" />{upload.busy ? t('common:saving') : hasToday ? t('photos.replaceToday') : t('photos.today')}
    </button>
  );
  return (
    <section className="dash-card photos-card" aria-labelledby="photos-title">
      <div className="card-title">
        <Camera size={20} aria-hidden="true" /><h2 id="photos-title">{t('photos.title')}</h2>
        {data?.photos.length > 0 && <span className="card-aside">{t('photos.count', { count: data.photos.length })}</span>}
      </div>
      {state.busy && <p className="dash-empty">{t('common:loading')}</p>}
      {!state.busy && !data && <p role="alert" className="dash-empty">{tMessage(state.error)}</p>}
      {data && data.photos.length === 0 && (
        <div className="profile-empty">
          <strong>{t('photos.emptyTitle')}</strong>
          <p>{t('photos.emptyText')}</p>
          {button}
        </div>
      )}
      {data && data.photos.length > 0 && (
        <>
          <Link to="/profile/photos" className="photo-strip" aria-label={t('photos.openAlbum')}>
            {data.photos.slice(0, 3).map(p => (
              <span key={p.date} className="photo-tile"><img src={p.thumbnail} alt={t('photos.alt', { date: shortDay(p.date) })} />
                <span className="photo-date">{shortDay(p.date)}</span></span>
            ))}
          </Link>
          <div className="settings-row">
            {button}
            <Link className="card-link" to="/profile/photos">{t('photos.openAlbum')}<ChevronRight size={16} aria-hidden="true" /></Link>
          </div>
          <Hint className="chart-note">{t('photos.note')}</Hint>
        </>
      )}
      {upload.error && <p role="alert">{tMessage(upload.error)}</p>}
      {upload.field}
    </section>
  );
}

export function DesignCard({ design, setAccount }) {
  const { t } = useTranslation('profile');
  const { authorized } = useAuth();
  const [error, setError] = useState('');
  async function choose(id) {
    setError('');
    applyDesign(id);   // sofort sichtbar, danach im Konto speichern
    try { setAccount(await updateSettings(authorized, { design: id })); }
    catch (e) { applyDesign(design); setError(e.message); }
  }
  return (
    <section className="dash-card design-card" aria-labelledby="design-title">
      <div className="card-title"><Palette size={20} aria-hidden="true" /><h2 id="design-title">{t('design.title')}</h2></div>
      <div className="design-options" role="group" aria-label={t('design.title')}>
        {THEMES.map(theme => (
          <button key={theme.id} type="button" aria-pressed={theme.id === design}
            className={`design-option${theme.id === design ? ' is-active' : ''}`} onClick={() => choose(theme.id)}>
            <span className="design-swatch" style={{ '--bg': theme.bg, '--accent': theme.accent }} aria-hidden="true" />
            {theme.name}{theme.id === design && <small>{t('design.active')}</small>}
          </button>
        ))}
      </div>
      {error && <p role="alert">{tMessage(error)}</p>}
    </section>
  );
}
