import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { FastForward, Info, RefreshCw, RotateCcw } from 'lucide-react';
import { usePlan } from '../context/PlanContext.jsx';
import { useAuth } from '../context/AuthContext.jsx';
import { resetSimulation, simulateNextWeek } from '../api/plan.js';
import ApiDownBanner from '../components/ApiDownBanner.jsx';
import SessionCard from '../components/SessionCard.jsx';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { fullDate, shortDate } from '../utils/planSummary.js';

// KI-Log Nr. 13, 16
export default function TrainingPage() {
  const { plan, busy, error, refresh } = usePlan();
  const { t } = useTranslation('training');
  const { authorized } = useAuth();
  const [simBusy, setSimBusy] = useState(false);
  const [simMessage, setSimMessage] = useState('');
  // Fehler werden über "error" angezeigt; hier nur abfangen
  const reload = () => refresh().catch(() => {});

  // Wochensimulation (nur mit Admin-Freigabe): nächste Woche bzw. zurück zur echten Woche
  async function simulate(action) {
    setSimBusy(true);
    setSimMessage('');
    try {
      await action(authorized);
      await refresh(true);
    } catch (e) {
      setSimMessage(e.message);
    } finally {
      setSimBusy(false);
    }
  }

  useEffect(() => { refresh().catch(() => {}); }, [refresh]);

  const sessions = plan?.sessions ?? [];
  const allCarried = sessions.length > 0 && sessions.every(s => s.carried);

  return (
    <div className="training">
      <header className="training-header">
        <div>
          <h1 className="training-title">{t('plan.title')}</h1>
          {plan && (
            <p className="training-sub">
              {shortDate(plan.weekStart)} – {fullDate(plan.weekEnd)}
              {' · '}{t('plan.sessions', { labels: sessions.map(s => s.label).join(', ') })}
            </p>
          )}
        </div>
        <button type="button" className="refresh-button" disabled={busy} onClick={reload}>
          <RefreshCw size={16} aria-hidden="true" />
          {t('plan.refresh')}
        </button>
      </header>

      {busy && <p role="status" className="training-status">{t('plan.loading')}</p>}
      <div className="training-banner">
        <ApiDownBanner missing={plan && !plan.exerciseDataAvailable}
          error={error} busy={busy} retry={reload} />
      </div>

      {plan && (
        <>
          {plan.simulation?.allowed && (
            <aside className="notice simulation-panel">
              <span className="notice-icon"><FastForward size={20} aria-hidden="true" /></span>
              <div>
                <h2>{t('simulation.title')}</h2>
                <p>{plan.simulation.offsetDays > 0
                  ? t('simulation.ahead', { count: plan.simulation.offsetDays / 7, date: fullDate(plan.today) })
                  : t('simulation.real')} {t('simulation.allOpen')}</p>
                <div className="simulation-actions">
                  <button type="button" className="btn-primary" disabled={simBusy || busy}
                    onClick={() => simulate(simulateNextWeek)}>
                    <FastForward size={16} aria-hidden="true" /> {t('simulation.next')}
                  </button>
                  {plan.simulation.offsetDays > 0 && (
                    <button type="button" className="refresh-button" disabled={simBusy || busy}
                      onClick={() => simulate(resetSimulation)}>
                      <RotateCcw size={16} aria-hidden="true" /> {t('simulation.back')}
                    </button>
                  )}
                </div>
                <p className="hint">{t('simulation.warning')}</p>
                {simMessage && <p role="alert" className="mark-message">{tMessage(simMessage)}</p>}
              </div>
            </aside>
          )}

          {allCarried && (
            <aside className="notice">
              <span className="notice-icon"><RefreshCw size={20} aria-hidden="true" /></span>
              <div>
                <h2>{t('carried.title')}</h2>
                <p>{t('carried.text')}</p>
              </div>
            </aside>
          )}

          <div className="session-grid">
            {sessions.map(s => <SessionCard key={s.sessionId} session={s} today={plan.today} />)}
          </div>

          <details className="panel plan-info">
            <summary>
              <Info size={18} aria-hidden="true" />
              {t('how.title')}
            </summary>
            <div className="plan-info-body">
              <p>{t('how.intro')}</p>
              <ul>
                {[1, 2, 3, 4, 5, 6, 7, 8].map(n => <li key={n}>{t(`how.i${n}`)}</li>)}
              </ul>
            </div>
          </details>
          {/* Haftungshinweis: kein medizinischer Rat (ausführlich in den Nutzungsbedingungen) */}
          <p className="health-note">
            {t('legal:notice.training')} <Link to="/nutzungsbedingungen">{t('legal:notice.more')}</Link>
          </p>
        </>
      )}
    </div>
  );
}