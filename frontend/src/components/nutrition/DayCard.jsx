import CountUp from '../CountUp.jsx';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Info, ChevronLeft, ChevronRight, Droplet } from 'lucide-react';
import { formatDate, formatNumber } from '../../utils/locale.js';
import { GOAL_LABELS, WATER_GOAL } from '../../utils/nutrition.js';
import Ring from './Rings.jsx';

// Tag wechseln: ‹ Heute, 17. Dezember ›. Frühere Tage (bis 7 zurück) sind nur zum Ansehen.
export function DayNav({ dates, selected, onSelect }) {
  const { t } = useTranslation('nutrition');
  if (!dates?.length) return null;
  const last = dates[dates.length - 1];
  const current = selected ?? last;
  const index = dates.indexOf(current);
  const go = step => { const next = dates[index + step]; if (next) onSelect(next === last ? null : next); };
  const label = current === last
    ? t('dayNav.today', { date: formatDate(current, { day: 'numeric', month: 'long' }) })
    : formatDate(current, { weekday: 'long', day: 'numeric', month: 'long' });
  return (
    <div className="day-nav" role="group" aria-label={t('dayNav.aria')}>
      <button type="button" className="round-button" aria-label={t('dayNav.prev')} disabled={index <= 0} onClick={() => go(-1)}>
        <ChevronLeft size={16} aria-hidden="true" /></button>
      <strong aria-live="polite">{label}</strong>
      <button type="button" className="round-button" aria-label={t('dayNav.next')} disabled={index >= dates.length - 1} onClick={() => go(1)}>
        <ChevronRight size={16} aria-hidden="true" /></button>
    </div>
  );
}

// Tageskarte: großer Kalorienring (gegessen von Ziel) und kleine Ringe für Eiweiß, Kohlenhydrate, Fett
export default function DayCard({ today, onWater }) {
  const { t } = useTranslation('nutrition');
  const tg = today.targets;
  const goal = tg.daily;
  const eaten = today.eaten;
  const sign = tg.goalAdjustmentPercent > 0 ? '+' : '';
  const [open, setOpen] = useState(false);
  const left = goal.kcal - eaten.kcal;
  const macros = [
    ['protein', t('macro.protein'), eaten.proteinG, goal.proteinG],
    ['carbs', t('macro.carbs'), eaten.carbsG, goal.carbsG],
    ['fat', t('macro.fat'), eaten.fatG, goal.fatG],
  ];
  return (
    <section className="card day-card" aria-label={t('targets.aria')}>
      <div className="day-top">
        <Ring value={eaten.kcal} goal={goal.kcal} size={132} stroke={13} kind="kcal"
          label={t('targets.ringLabel', { eaten: formatNumber(eaten.kcal), goal: formatNumber(goal.kcal) })}>
          <strong><CountUp value={eaten.kcal} format={n => formatNumber(Math.round(n))} /></strong>
          <span>{t('targets.ofKcal', { goal: formatNumber(goal.kcal) })}</span>
        </Ring>
        <div className="day-side">
          <p className="day-stat">
            <small>{left >= 0 ? t('targets.left') : t('targets.over')}
              <button type="button" className="info-dot" aria-label={t('targets.howCalc')} aria-expanded={open} onClick={() => setOpen(o => !o)}>
                <Info size={14} aria-hidden="true" /></button></small>
            <strong className={left >= 0 ? 'is-left' : 'is-over'}>{formatNumber(Math.abs(left))} {t('common:kcal')}</strong>
          </p>
          {onWater
            ? (
              <button type="button" className="water-chip" onClick={onWater}>
                <Droplet size={14} aria-hidden="true" /> {t('water.label', { count: today.water ?? 0, goal: WATER_GOAL })}
              </button>
            )
            : <span className="water-chip"><Droplet size={14} aria-hidden="true" /> {t('water.label', { count: today.water ?? 0, goal: WATER_GOAL })}</span>}
        </div>
      </div>
      <ul className="macro-rings">
        {macros.map(([kind, label, value, target]) => (
          <li key={kind}>
            <Ring value={value} goal={target} size={34} stroke={4} kind={kind}
              label={`${label}: ${value} / ${target} ${t('common:gram')}`} />
            <span>
              <small>{kind === 'carbs' ? t('macro.carbsShort') : label}</small>
              <strong>{formatNumber(value)}/{formatNumber(target)} {t('common:gram')}</strong>
            </span>
          </li>
        ))}
      </ul>
      {open && (
        <ul className="targets-explain">
          <li>{t('targets.goal', { goal: GOAL_LABELS[tg.goal] ?? tg.goal, percent: `${sign}${tg.goalAdjustmentPercent}` })}</li>
          <li>{t('targets.explain.bmr', { value: formatNumber(tg.bmr) })}</li>
          <li>{t('targets.explain.activity', { factor: formatNumber(tg.activityFactor, { maximumFractionDigits: 3 }), value: formatNumber(tg.maintenance) })}</li>
          <li>{t('targets.explain.adjust', { percent: `${sign}${tg.goalAdjustmentPercent}`, kcal: formatNumber(goal.kcal) })}</li>
          <li>{t('targets.explain.protein', { perKg: formatNumber(tg.proteinPerKg, { maximumFractionDigits: 2 }) })}</li>
        </ul>
      )}
    </section>
  );
}
