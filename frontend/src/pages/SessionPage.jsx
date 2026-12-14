import { useEffect } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft, CalendarDays, Dumbbell, Flame, Info, Layers, Lock, Pencil, RefreshCw, TrendingUp, Trophy,
} from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { usePlan } from '../context/PlanContext.jsx';
import { formatNumber, unitLabel } from '../utils/locale.js';
import ExerciseRow from '../components/ExerciseRow.jsx';
import ApiDownBanner from '../components/ApiDownBanner.jsx';
import {
  availability, fullDate, sessionProgress, sessionState, weekdayName,
} from '../utils/planSummary.js';
import { currentExerciseId, sessionSummary } from '../utils/exerciseStats.js';

const fmt = n => formatNumber(Math.round(Number(n) || 0));

// Zusammenfassung, sobald jede Übung der Einheit eingetragen ist
function SessionSummary({ session }) {
  const { t } = useTranslation('training');
  const s = sessionSummary(session);
  if (!s.exercises) return null;
  return (
    <section className="session-summary" aria-labelledby="summary-title">
      <h2 id="summary-title">{t('summary.title')}</h2>
      <ul className="summary-tiles">
        <li><Dumbbell size={18} aria-hidden="true" className="icon-dumbbell" /><strong>{s.exercises}</strong><span>{t('summary.exercises', { count: s.exercises })}</span></li>
        <li><Layers size={18} aria-hidden="true" /><strong>{s.sets}</strong><span>{t('summary.sets', { count: s.sets })}</span></li>
        <li><TrendingUp size={18} aria-hidden="true" /><strong>{s.volume ? `≈ ${fmt(s.volume)} ${unitLabel('kg')}` : '–'}</strong><span>{t('summary.volume')}</span></li>
        <li><Trophy size={18} aria-hidden="true" /><strong>{s.newBests}</strong><span>{t('summary.newBests', { count: s.newBests })}</span></li>
        <li className="is-kcal"><Flame size={18} aria-hidden="true" /><strong>{s.kcal == null ? '–' : `≈ ${fmt(s.kcal)} ${t('common:kcal')}`}</strong><span>{t('summary.burned')}</span></li>
      </ul>
      <p className="chart-note">
        {s.improved > 0 && `${t('summary.improved', { improved: s.improved, total: s.exercises })} `}
        {t('summary.note')}
      </p>
    </section>
  );
}

// KI-Log Nr. 27
export default function SessionPage() {
  const { id } = useParams();
  const { t } = useTranslation('training');
  const { plan, busy, error, refresh } = usePlan();
  const reload = () => refresh().catch(() => {});

  useEffect(() => { if (!plan) refresh().catch(() => {}); }, [plan, refresh]);

  const session = plan?.sessions?.find(s => String(s.sessionId) === id);
  const state = session ? sessionState(session, plan.today) : null;
  const access = session ? availability(session, plan.today) : null;
  const progress = session ? sessionProgress(session) : null;
  const current = currentExerciseId(session);
  const dateText = session?.date
    ? `${weekdayName(session.date)} · ${fullDate(session.date)}`
    : '';

  return (
    <div className="session-detail">
      <Link className="back-link" to="/training">
        <ArrowLeft size={18} aria-hidden="true" />
        {t('session.back')}
      </Link>
      {busy && <p role="status" className="detail-status">{t('session.loading')}</p>}
      <div className="detail-banner">
        <ApiDownBanner missing={plan && !plan.exerciseDataAvailable}
          error={error} busy={busy} retry={reload} />
      </div>
      {session
        ? <>
            <header className="detail-header">
              <div className="detail-title-row">
                <h1 className="detail-title">{t('session.title', { label: session.label })}</h1>
                <span className={`status-text status-text--${state.key}`}>{state.label}</span>
              </div>
              <p className="detail-meta">
                {dateText && (
                  <span><CalendarDays size={16} aria-hidden="true" />{dateText}</span>
                )}
                {session.carried && (
                  <span><RefreshCw size={16} aria-hidden="true" />{t('session.skipped')}</span>
                )}
              </p>
              <div className="detail-progress">
                <span>{t('session.recorded', { recorded: progress.recorded, total: progress.total })}</span>
                <div className="progress" role="progressbar" aria-label={t('session.recordedLabel')}
                  aria-valuemin={0} aria-valuemax={100} aria-valuenow={progress.percent}>
                  <span style={{ '--value': `${progress.percent}%` }} />
                </div>
                <span className="progress-value">{progress.percent} %</span>
              </div>
              <p className={`session-availability${access.open ? '' : ' is-locked'}`}>
                {access.open ? <Pencil size={14} aria-hidden="true" /> : <Lock size={14} aria-hidden="true" />}
                {access.text}
              </p>
            </header>

            <aside className="notice">
              <span className="notice-icon"><Info size={20} aria-hidden="true" /></span>
              <div>
                <p>{t('session.hint1')}</p>
                <p>{t('session.hint2')}</p>
                {!session.available && <p className="notice-strong">{t('session.locked')}</p>}
              </div>
            </aside>

            <h2 className="visually-hidden">{t('session.exercises')}</h2>
            <ul className="exercise-list">
              {(session.exercises ?? []).map(e => (
                <ExerciseRow key={e.planExerciseId} exercise={e}
                  current={e.planExerciseId === current} sessionId={session.sessionId} />
              ))}
            </ul>
            {progress.total > 0 && progress.recorded === progress.total && <SessionSummary session={session} />}
          </>
        : !busy && <p className="detail-empty">{t('session.notFound')}</p>}
    </div>
  );
}