import { useEffect, useState } from 'react';
import { FastForward, Info, RefreshCw, RotateCcw } from 'lucide-react';
import { usePlan } from '../context/PlanContext.jsx';
import { useAuth } from '../context/AuthContext.jsx';
import { resetSimulation, simulateNextWeek } from '../api/plan.js';
import ApiDownBanner from '../components/ApiDownBanner.jsx';
import SessionCard from '../components/SessionCard.jsx';
import { shortDate } from '../utils/planSummary.js';

// KI-Log Nr. 13, 16
export default function TrainingPage() {
  const { plan, busy, error, refresh } = usePlan();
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
          <h1 className="training-title">Training plan</h1>
          {plan && (
            <p className="training-sub">
              {shortDate(plan.weekStart)} – {shortDate(plan.weekEnd)}/{plan.weekEnd.slice(0, 4)}
              {' · '}Sessions {sessions.map(s => s.label).join(', ')}
            </p>
          )}
        </div>
        <button type="button" className="refresh-button" disabled={busy} onClick={reload}>
          <RefreshCw size={16} aria-hidden="true" />
          Refresh plan
        </button>
      </header>

      {busy && <p role="status" className="training-status">Loading training plan...</p>}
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
                <h2>Week simulation</h2>
                <p>{plan.simulation.offsetDays > 0
                  ? `You are ${plan.simulation.offsetDays / 7} week(s) ahead (simulated date ${plan.today}).`
                  : 'You are in the real week.'} All sessions of the current week can be recorded.</p>
                <div className="simulation-actions">
                  <button type="button" className="btn-primary" disabled={simBusy || busy}
                    onClick={() => simulate(simulateNextWeek)}>
                    <FastForward size={16} aria-hidden="true" /> Next week
                  </button>
                  {plan.simulation.offsetDays > 0 && (
                    <button type="button" className="refresh-button" disabled={simBusy || busy}
                      onClick={() => simulate(resetSimulation)}>
                      <RotateCcw size={16} aria-hidden="true" /> Back to real week
                    </button>
                  )}
                </div>
                <p className="hint">Back to real week deletes all simulated weeks and their results.</p>
                {simMessage && <p role="alert" className="mark-message">{simMessage}</p>}
              </div>
            </aside>
          )}

          {allCarried && (
            <aside className="notice">
              <span className="notice-icon"><RefreshCw size={20} aria-hidden="true" /></span>
              <div>
                <h2>Last week had no recorded results</h2>
                <p>Missed sessions do not lower your targets. Just continue where you left off.</p>
              </div>
            </aside>
          )}

          <div className="session-grid">
            {sessions.map(s => <SessionCard key={s.sessionId} session={s} today={plan.today} />)}
          </div>

          <details className="panel plan-info">
            <summary>
              <Info size={18} aria-hidden="true" />
              How your plan works
            </summary>
            <div className="plan-info-body">
              <p>Start suggestions are estimates. After your first result, the app only uses what you actually did.</p>
              <ul>
                <li>Three full-body sessions per week: 5 exercises for beginners, 6 for advanced. Chest and back are trained three times, legs, shoulders and core twice.</li>
                <li>Exercises rotate every week and fit your goal, level and equipment. Use "Alternative" to swap an exercise for another one of the same muscle group.</li>
                <li>Muscle gain: 3 sets of 10. Fat loss: 3 sets of 15. Health: 2 sets of 15.</li>
                <li>After each exercise, enter only the weight and the repetitions you managed.</li>
                <li>Your repetitions set the next weight (muscle gain, for 15-rep goals 18 / 15 / 12): 12 or more → about +5 to 10 %; 10–11 → one weight step up; 8–9 → same weight again; under 8 → one step down.</li>
                <li>Missed sessions change nothing; after a break of 3 weeks or more you restart with about 10 % less.</li>
                <li>Bodyweight exercises: 12 or more (18) → harder variant, under 8 (12) → easier variant, otherwise one more repetition.</li>
                <li>Changes to your profile apply from the next Monday.</li>
              </ul>
            </div>
          </details>
        </>
      )}
    </div>
  );
}