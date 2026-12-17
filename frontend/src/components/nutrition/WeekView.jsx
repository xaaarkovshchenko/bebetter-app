import { useTranslation } from 'react-i18next';
import { Lightbulb } from 'lucide-react';
import { formatDate, formatNumber } from '../../utils/locale.js';
import { weekSummary } from '../../utils/nutrition.js';

// Woche: kcal je Tag gegen das Ziel, Ø Eiweiß, Tage im Ziel (±10 %), Eiweiß je Tag
export default function WeekView({ history, goal }) {
  const { t } = useTranslation('nutrition');
  if (!history) return <p role="status">{t('common:loading')}</p>;
  const s = weekSummary(history, goal);
  const max = Math.max(goal.kcal * 1.15, ...history.map(d => d.eaten.kcal));
  const lastIndex = history.length - 1;
  const first = history[0].date;
  const last = history[lastIndex].date;
  const day = d => formatDate(d.date, { weekday: 'short' });
  return (
    <div className="week-view">
      <section className="card week-card" aria-label={t('week.aria')}>
        <h2 className="section-title">{t('week.range', {
          from: formatDate(first, { day: 'numeric', month: 'short' }), to: formatDate(last, { day: 'numeric', month: 'short' }) })}</h2>
        <div className="week-chart" role="img" aria-label={t('week.chartLabel', { goal: formatNumber(goal.kcal) })}>
          <div className="week-plot">
            <span className="week-goal" style={{ bottom: `${(goal.kcal / max) * 100}%` }}>
              <span>{t('week.goal', { goal: formatNumber(goal.kcal) })}</span></span>
            {history.map((d, i) => {
              const over = d.eaten.kcal > goal.kcal * 1.05;
              return (
                <div key={d.date} className={`week-col${i === lastIndex ? ' is-today' : ''}`}>
                  <span className={`wk-bar${over ? ' is-over' : ''}${d.logged ? '' : ' is-empty'}`}
                    style={{ height: `${d.logged ? Math.max(3, (d.eaten.kcal / max) * 100) : 3}%` }}>
                    {d.logged && <em>{formatNumber(d.eaten.kcal)}</em>}
                  </span>
                </div>
              );
            })}
          </div>
          <div className="week-days">
            {history.map((d, i) => <span key={d.date} className={i === lastIndex ? 'is-today' : ''}>{day(d)}</span>)}
          </div>
        </div>
        <ul className="week-tiles">
          <li><small>{t('week.avgProtein')}</small><strong>{s.counted ? `${formatNumber(s.avgProtein)} ${t('common:gram')}` : '–'}</strong>
            <small>{t('week.target', { goal: `${formatNumber(goal.proteinG)} ${t('common:gram')}` })}</small></li>
          <li><small>{t('week.daysInGoal')}</small><strong>{s.inGoal} / {s.counted}</strong>
            <small>{t('week.tolerance')}</small></li>
          <li><small>{t('week.avgKcal')}</small><strong>{s.counted ? formatNumber(s.avgKcal) : '–'}</strong>
            <small>{t('week.target', { goal: formatNumber(goal.kcal) })}</small></li>
        </ul>
        <p className="training-sub">{t('week.hint')}</p>
      </section>

      {s.counted > 0 && (
        <p className="card tip-line week-review"><Lightbulb size={18} aria-hidden="true" />
          <span>{s.lowProtein.length
            ? t('week.reviewLow', { inGoal: s.inGoal, counted: s.counted, days: s.lowProtein.map(d => formatDate(d.date, { weekday: 'long' })).join(', ') })
            : t('week.reviewGood', { inGoal: s.inGoal, counted: s.counted })}</span></p>
      )}
    </div>
  );
}
