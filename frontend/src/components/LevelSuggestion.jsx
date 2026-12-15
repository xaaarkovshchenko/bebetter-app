import { useEffect, useState } from 'react';
import { TrendingUp } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../context/AuthContext.jsx';
import { acceptLevelSuggestion, dismissLevelSuggestion, loadLevelSuggestion } from '../api/profile.js';
import { formatDate, formatNumber } from '../utils/locale.js';
import Hint from './Hint.jsx';

// Vorschlag „Wechsel auf Fortgeschritten“ (Regel im Backend: rules/LevelCheck.java).
// Erscheint nur, wenn das Backend show = true meldet; danach bleibt eine kurze Bestätigung stehen.
export default function LevelSuggestion() {
  const { user, authorized } = useAuth();
  const { t } = useTranslation('home');
  const [data, setData] = useState(null);
  const [state, setState] = useState('idle');   // idle | busy | accepted | later | error

  useEffect(() => {
    let active = true;
    loadLevelSuggestion(authorized)
      .then(d => { if (active) setData(d); })
      .catch(() => {});
    return () => { active = false; };
  }, [user?.userId]);

  if (!data || (!data.show && state === 'idle')) return null;

  const date = formatDate(data.nextPlanFrom, { weekday: 'short', day: 'numeric', month: 'short' });

  async function run(action, next) {
    setState('busy');
    try {
      await action(authorized);
      setState(next);
    } catch {
      setState('error');
    }
  }

  if (state === 'accepted' || state === 'later') {
    return (
      <section className="dash-card level-card" role="status">
        <p className="dash-muted">{state === 'accepted' ? t('levelUp.done', { date }) : t('levelUp.laterNote')}</p>
      </section>
    );
  }

  return (
    <section className="dash-card level-card" aria-labelledby="level-title">
      <div className="card-title">
        <TrendingUp size={20} aria-hidden="true" />
        <h2 id="level-title">{t('levelUp.title')}</h2>
      </div>
      <p className="dash-muted">{t('levelUp.lead')}</p>
      <dl className="level-stats">
        <div><dt>{t('levelUp.weeks')}</dt><dd>{formatNumber(data.weeks)}</dd></div>
        <div><dt>{t('levelUp.trainings')}</dt><dd>{formatNumber(data.trainings)}</dd></div>
        <div>
          <dt>{t('levelUp.progressed', { window: data.windowWeeks })}</dt>
          <dd>{t('levelUp.progressedValue', { progressed: data.progressed, checked: data.checked })}</dd>
        </div>
      </dl>
      <Hint label={t('levelUp.why')}>
        <p>{t('levelUp.rule', { weeks: data.minWeeks, trainings: data.minTrainings, window: data.windowWeeks })}</p>
        <p>{t('levelUp.changes')}</p>
      </Hint>
      {state === 'error' && <p role="alert" className="mark-message">{t('levelUp.error')}</p>}
      <div className="level-actions">
        <button type="button" className="btn-primary" disabled={state === 'busy'}
          onClick={() => run(acceptLevelSuggestion, 'accepted')}>{t('levelUp.accept', { date })}</button>
        <button type="button" disabled={state === 'busy'}
          onClick={() => run(dismissLevelSuggestion, 'later')}>{t('levelUp.later')}</button>
      </div>
    </section>
  );
}
