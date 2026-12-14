import { useState } from 'react';
import { Check, Minus, Plus, Save } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { useAuth } from '../context/AuthContext.jsx';
import { usePlan } from '../context/PlanContext.jsx';
import { saveMark } from '../api/marks.js';
import {
  initialResultForm, resultErrors, resultPayload, stepValue, weightStep,
} from '../utils/markValidation.js';

// Eingabe nach der Übung: nur Gewicht und erreichte Wiederholungen.
// „Ziel erreicht“ und das nächste Gewicht berechnet der Server aus den Wiederholungen.
// −/+ Knöpfe für die Bedienung im Studio; Tippen bleibt möglich.
// saveLabel: Text des Speichern-Knopfs; onSaved: danach z. B. zur nächsten Übung wechseln.
function Stepper({ id, label, value, step, decimals, invalid, onChange }) {
  const { t } = useTranslation('training');
  return (
    <label htmlFor={id}>
      {label}
      <span className="stepper">
        <button type="button" onClick={() => onChange(stepValue(value, -step, decimals))}
          aria-label={t('form.less', { label })}><Minus size={18} aria-hidden="true" /></button>
        <input id={id} inputMode={decimals ? 'decimal' : 'numeric'} value={value}
          aria-invalid={invalid} onChange={e => onChange(e.target.value)} />
        <button type="button" onClick={() => onChange(stepValue(value, step, decimals))}
          aria-label={t('form.more', { label })}><Plus size={18} aria-hidden="true" /></button>
      </span>
    </label>
  );
}

export default function MarkForm({ sessionId, exercise, available, saveLabel, onSaved }) {
  const { authorized } = useAuth();
  const { refresh } = usePlan();
  const { t } = useTranslation('training');
  const [form, setForm] = useState(() => initialResultForm(exercise));
  const [errors, setErrors] = useState({});
  const [pending, setPending] = useState(false);
  const [message, setMessage] = useState('');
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
      onSaved?.();
    } catch (error) {
      setMessage(saved
        ? t('form.savedNoRefresh')
        : tMessage(error.message));
    } finally {
      setPending(false);
    }
  }

  return (
    <form className="result-form" onSubmit={submit} noValidate>
      <fieldset disabled={pending || !available}>
        <legend className="result-legend">{t('form.legend')}</legend>
        <div className="result-inputs">
          {!exercise.bodyweight && (
            <Stepper id={`${id}-weight`} value={form.weight} step={weightStep(exercise.loadType)} decimals
              invalid={Boolean(errors.weight)} onChange={v => change('weight', v)}
              label={exercise.loadType === 'ASSISTED' ? t('form.assistance')
                : exercise.loadType === 'PER_HAND' ? t('form.weightPerHand') : t('form.weight')} />
          )}
          <Stepper id={`${id}-reps`} label={t('form.reps')} value={form.reps} step={1}
            invalid={Boolean(errors.reps)} onChange={v => change('reps', v)} />
        </div>
        {(errors.weight || errors.reps) && (
          <p role="alert" className="mark-message">{tMessage(errors.weight || errors.reps)}</p>
        )}
        <button type="submit" className={`mark-toggle${exercise.result ? ' is-done' : ''}`}>
          <span className="mark-check" aria-hidden="true">
            {exercise.result ? <Check size={16} strokeWidth={3} /> : <Save size={16} />}
          </span>
          {pending ? t('common:saving') : saveLabel ?? (exercise.result ? t('form.update') : t('form.save'))}
        </button>
      </fieldset>
      {message && <p role="status" className="mark-message">{message}</p>}
    </form>
  );
}
