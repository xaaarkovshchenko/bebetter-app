import { useEffect } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft, CalendarDays, Dumbbell, Flame, Info, Layers, Lock, Pencil, RefreshCw, TrendingUp, Trophy,
} from 'lucide-react';
import { usePlan } from '../context/PlanContext.jsx';
import ExerciseRow from '../components/ExerciseRow.jsx';
import ApiDownBanner from '../components/ApiDownBanner.jsx';
import {
  availability, sessionProgress, sessionState, shortDate, weekdayName,
} from '../utils/planSummary.js';
import { currentExerciseId, sessionSummary } from '../utils/exerciseStats.js';

const fmt = n => Math.round(Number(n) || 0).toLocaleString('en-US');

// Zusammenfassung, sobald jede Übung der Einheit eingetragen ist
function SessionSummary({ session }) {
  const s = sessionSummary(session);
  if (!s.exercises) return null;
  return (
    <section className="session-summary" aria-labelledby="summary-title">
      <h2 id="summary-title">Session complete</h2>
      <ul className="summary-tiles">
        <li><Dumbbell size={18} aria-hidden="true" className="icon-dumbbell" /><strong>{s.exercises}</strong><span>exercises</span></li>
        <li><Layers size={18} aria-hidden="true" /><strong>{s.sets}</strong><span>sets</span></li>
        <li><TrendingUp size={18} aria-hidden="true" /><strong>{s.volume ? `≈ ${fmt(s.volume)} kg` : '–'}</strong><span>volume</span></li>
        <li><Trophy size={18} aria-hidden="true" /><strong>{s.newBests}</strong><span>{s.newBests === 1 ? 'new best' : 'new bests'}</span></li>
        <li className="is-kcal"><Flame size={18} aria-hidden="true" /><strong>{s.kcal == null ? '–' : `≈ ${fmt(s.kcal)} kcal`}</strong><span>burned (estimate)</span></li>
      </ul>
      <p className="chart-note">
        {s.improved > 0 && `${s.improved} of ${s.exercises} exercises better than last time. `}
        Volume = sets × reps × weight of your recorded set. Calories are estimated from your body weight,
        the exercise type and about 2 minutes per set (±20 %).
      </p>
    </section>
  );
}

// KI-Log Nr. 27
export default function SessionPage() {
  const { id } = useParams();
  const { plan, busy, error, refresh } = usePlan();
  const reload = () => refresh().catch(() => {});

  useEffect(() => { if (!plan) refresh().catch(() => {}); }, [plan, refresh]);

  const session = plan?.sessions?.find(s => String(s.sessionId) === id);
  const state = session ? sessionState(session, plan.today) : null;
  const access = session ? availability(session, plan.today) : null;
  const progress = session ? sessionProgress(session) : null;
  const current = currentExerciseId(session);
  const dateText = session?.date
    ? `${weekdayName(session.date)} · ${shortDate(session.date)}/${session.date.slice(0, 4)}`
    : '';

  return (
    <div className="session-detail">
      <Link className="back-link" to="/training">
        <ArrowLeft size={18} aria-hidden="true" />
        Back to training overview
      </Link>
      {busy && <p role="status" className="detail-status">Loading session...</p>}
      <div className="detail-banner">
        <ApiDownBanner missing={plan && !plan.exerciseDataAvailable}
          error={error} busy={busy} retry={reload} />
      </div>
      {session
        ? <>
            <header className="detail-header">
              <div className="detail-title-row">
                <h1 className="detail-title">Session {session.label}</h1>
                <span className={`status-text status-text--${state.key}`}>{state.label}</span>
              </div>
              <p className="detail-meta">
                {dateText && (
                  <span><CalendarDays size={16} aria-hidden="true" />{dateText}</span>
                )}
                {session.carried && (
                  <span><RefreshCw size={16} aria-hidden="true" />Last week this session was skipped.</span>
                )}
              </p>
              <div className="detail-progress">
                <span>{progress.recorded} / {progress.total} recorded</span>
                <div className="progress" role="progressbar" aria-label="Session recorded"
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
                <p>After each exercise, enter the weight and the repetitions you managed. The app
                  works out the next weight from your repetitions.</p>
                <p>Corrections are possible from the training day until Sunday of this week.</p>
                {!session.available && <p className="notice-strong">This session cannot be edited right now.</p>}
              </div>
            </aside>

            <h2 className="visually-hidden">Exercises</h2>
            <ul className="exercise-list">
              {(session.exercises ?? []).map(e => (
                <ExerciseRow key={e.planExerciseId} exercise={e} today={plan.today}
                  current={e.planExerciseId === current}
                  sessionId={session.sessionId} available={session.available} />
              ))}
            </ul>
            {progress.total > 0 && progress.recorded === progress.total && <SessionSummary session={session} />}
          </>
        : !busy && <p className="detail-empty">Session not found in your current plan. After a week change,
            please go back to the training overview.</p>}
    </div>
  );
}