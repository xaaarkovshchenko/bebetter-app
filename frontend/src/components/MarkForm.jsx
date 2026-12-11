import { useState } from 'react';
import { Check, Save } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { usePlan } from '../context/PlanContext.jsx';
import { saveMark } from '../api/marks.js';
import {
  initialResultForm, resultErrors, resultPayload, upperReps,
} from '../utils/markValidation.js';

// Eingabe nach der Übung: bestes Satzergebnis, Vorgabe geschafft, Obergrenze in allen Sätzen.
export default function MarkForm({ sessionId, exercise, available }) {
  const { authorized } = useAuth();
  const { refresh } = usePlan();
  const [form, setForm] = useState(() => initialResultForm(exercise));
  const [errors, setErrors] = useState({});
  const [pending, setPending] = useState(false);
  const [message, setMessage] = useState('');
  const upper = upperReps(exercise.reps);
  const id = `ex-${exercise.planExerciseId}`;

  const change = (name, value) => setForm(f => ({ ...f, [name]: value }));

  async function submit(event) {
    event.preventDefault();
    if (pending || !available) return;
    const found = resultErrors(form, exercise);
    setErrors(found);
    if (Object.keys(found).length) return;
    setPending(true);
    setMessage('');
    let saved = false;
    try {
      await saveMark(authorized, resultPayload(sessionId, exercise, form));
      saved = true;
      await refresh(true);
    } catch (error) {
      setMessage(saved
        ? 'Saved, but the view could not be refreshed. Please reload.'
        : error.message);
    } finally {
      setPending(false);
    }
  }

  return (
    <form className="result-form" onSubmit={submit} noValidate>
      <fieldset disabled={pending || !available}>
        <legend className="result-legend">Your best set today</legend>
        <div className="result-inputs">
          {!exercise.bodyweight && (
            <label htmlFor={`${id}-weight`}>
              {exercise.loadType === 'ASSISTED' ? 'Assistance (kg)'
                : exercise.loadType === 'PER_HAND' ? 'Weight per hand (kg)' : 'Weight (kg)'}
              <input id={`${id}-weight`} inputMode="decimal" value={form.weight}
                aria-invalid={Boolean(errors.weight)}
                onChange={e => change('weight', e.target.value)} />
            </label>
          )}
          <label htmlFor={`${id}-reps`}>
            Repetitions
            <input id={`${id}-reps`} inputMode="numeric" value={form.reps}
              aria-invalid={Boolean(errors.reps)}
              onChange={e => change('reps', e.target.value)} />
          </label>
        </div>
        {(errors.weight || errors.reps) && (
          <p role="alert" className="mark-message">{errors.weight || errors.reps}</p>
        )}
        <label className="result-check">
          <input type="checkbox" checked={form.done} onChange={e => change('done', e.target.checked)} />
          I reached today's target
        </label>
        {upper && (
          <label className="result-check">
            <input type="checkbox" checked={form.allSets}
              onChange={e => change('allSets', e.target.checked)} />
            {upper} clean reps in all {exercise.sets} sets with this {exercise.bodyweight ? 'variant' : 'weight'}
          </label>
        )}
        <button type="submit" className={`mark-toggle${exercise.result ? ' is-done' : ''}`}>
          <span className="mark-check" aria-hidden="true">
            {exercise.result ? <Check size={16} strokeWidth={3} /> : <Save size={16} />}
          </span>
          {pending ? 'Saving...' : exercise.result ? 'Update result' : 'Save result'}
        </button>
      </fieldset>
      {message && <p role="status" className="mark-message">{message}</p>}
    </form>
  );
}
