import { useState } from 'react';
import { Check, Minus, Plus, Save, X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { useAuth } from '../context/AuthContext.jsx';
import { usePlan } from '../context/PlanContext.jsx';
import { saveMark } from '../api/marks.js';
import {
  addSet, bestSet, initialResultForm, initialSetMode, initialSets, resultErrors, resultPayload,
  SET_MODE_KEY, SETS_MAX, setErrors as checkSets, setsPayload, stepValue, weightStep,
} from '../utils/markValidation.js';
import { resultText } from '../utils/planSummary.js';

// Eingabe nach der Übung: nur der beste Satz (Gewicht und Wiederholungen) oder jeder Satz einzeln.
// „Ziel erreicht“ und das nächste Gewicht berechnet der Server aus den Wiederholungen.
// −/+ Knöpfe für die Bedienung im Studio; Tippen bleibt möglich.
// saveLabel: Text des Speichern-Knopfs; onSaved: danach z. B. zur nächsten Übung wechseln.
function Stepper({ id, label, value, step, decimals, invalid, onChange, compact }) {
  const { t } = useTranslation('training');
  return (
    <label htmlFor={id} className={compact ? 'set-field' : undefined}>
      {compact ? <span className="sr-only">{label}</span> : label}
      <span className={`stepper${compact ? ' stepper--compact' : ''}`}>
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

function readMode() {
  try { return localStorage.getItem(SET_MODE_KEY); } catch { return null; }
}

function storeMode(mode) {
  try { localStorage.setItem(SET_MODE_KEY, mode); } catch { /* privater Modus */ }
}

// Jeder Satz eine Zeile: Nummer zum Abhaken, Gewicht, Wiederholungen, letzte Zeile entfernen
function SetRows({ id, exercise, sets, errors, onChange, onAdd, onRemove }) {
  const { t } = useTranslation('training');
  const weightLabel = exercise.loadType === 'ASSISTED' ? t('form.assistance')
    : exercise.loadType === 'PER_HAND' ? t('form.weightPerHand') : t('form.weight');
  return (
    <div className="set-list">
      <div className={`set-row set-head${exercise.bodyweight ? ' is-bodyweight' : ''}`} aria-hidden="true">
        <span>{t('sets.set')}</span>
        {!exercise.bodyweight && <span>{weightLabel}</span>}
        <span>{t('form.reps')}</span>
      </div>
      <ol>
        {sets.map((set, i) => {
          const n = i + 1;
          return (
            <li key={i} className={`set-row${set.done ? ' is-done' : ''}${exercise.bodyweight ? ' is-bodyweight' : ''}`}>
              <button type="button" className="set-tick" aria-pressed={set.done}
                aria-label={set.done ? t('sets.untick', { n }) : t('sets.tick', { n })}
                onClick={() => onChange(i, 'done', !set.done)}>
                {set.done ? <Check size={18} strokeWidth={3} aria-hidden="true" /> : n}
              </button>
              {!exercise.bodyweight && (
                <Stepper compact id={`${id}-set${n}-weight`} value={set.weight} step={weightStep(exercise.loadType)} decimals
                  invalid={Boolean(errors[i]) && /weight/i.test(errors[i])} onChange={v => onChange(i, 'weight', v)}
                  label={t('sets.weightOf', { n, label: weightLabel })} />
              )}
              <Stepper compact id={`${id}-set${n}-reps`} value={set.reps} step={1}
                invalid={Boolean(errors[i]) && /repetition/i.test(errors[i])} onChange={v => onChange(i, 'reps', v)}
                label={t('sets.repsOf', { n })} />
              {errors[i] && <p role="alert" className="mark-message set-error">{t('sets.setLabel', { n })}: {tMessage(errors[i])}</p>}
            </li>
          );
        })}
      </ol>
      <div className="set-actions">
        <button type="button" className="muscle-chip" onClick={onAdd} disabled={sets.length >= SETS_MAX}>
          <Plus size={15} aria-hidden="true" />{t('sets.add')}
        </button>
        {sets.length > 1 && (
          <button type="button" className="muscle-chip" onClick={onRemove}>
            <X size={15} aria-hidden="true" />{t('sets.removeLast')}
          </button>
        )}
      </div>
    </div>
  );
}

export default function MarkForm({ sessionId, exercise, available, saveLabel, onSaved }) {
  const { authorized } = useAuth();
  const { refresh } = usePlan();
  const { t } = useTranslation('training');
  const [mode, setMode] = useState(() => initialSetMode(exercise, readMode()));
  const [form, setForm] = useState(() => initialResultForm(exercise));
  const [sets, setSets] = useState(() => initialSets(exercise));
  const [errors, setErrors] = useState({});
  const [pending, setPending] = useState(false);
  const [message, setMessage] = useState('');
  const id = `ex-${exercise.planExerciseId}`;
  const best = mode === 'sets' ? bestSet(sets, exercise.loadType) : null;
  const ticked = sets.filter(s => s.done).length;

  const change = (name, value) => setForm(f => ({ ...f, [name]: value }));
  const changeSet = (index, name, value) => {
    setSets(list => list.map((s, i) => (i === index ? { ...s, [name]: value } : s)));
    setErrors({});
  };
  const chooseMode = next => {
    setMode(next);
    setErrors({});
    storeMode(next);
  };

  async function submit(event) {
    event.preventDefault();
    if (pending || !available) return;
    const found = mode === 'sets' ? checkSets(sets, exercise) : resultErrors(form, exercise);
    setErrors(found);
    if (Object.keys(found).length) return;
    setPending(true);
    setMessage('');
    let saved = false;
    try {
      await saveMark(authorized, mode === 'sets'
        ? setsPayload(sessionId, exercise, sets)
        : resultPayload(sessionId, exercise, form));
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

  const label = saveLabel ?? (exercise.result ? t('form.update') : t('form.save'));

  return (
    <form className="result-form" onSubmit={submit} noValidate>
      <fieldset disabled={pending || !available}>
        <legend className="result-legend">{t('form.legend')}</legend>
        <div className="muscle-chips set-mode" role="group" aria-label={t('sets.modeLabel')}>
          {['best', 'sets'].map(m => (
            <button key={m} type="button" className={`muscle-chip${mode === m ? ' is-active' : ''}`}
              aria-pressed={mode === m} onClick={() => chooseMode(m)}>
              {m === 'best' ? t('sets.modeBest') : t('sets.modeEach')}
            </button>
          ))}
        </div>
        {mode === 'best' ? (
          <>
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
          </>
        ) : (
          <>
            <SetRows id={id} exercise={exercise} sets={sets} errors={errors}
              onChange={changeSet}
              onAdd={() => setSets(addSet)}
              onRemove={() => setSets(list => list.slice(0, -1))} />
            {errors.none && <p role="alert" className="mark-message">{tMessage(errors.none)}</p>}
            <p className="set-best" aria-live="polite">
              {best
                ? t('sets.best', { result: resultText(best, exercise.loadType) })
                : t('sets.tickHint')}
            </p>
          </>
        )}
        <button type="submit" className={`mark-toggle${exercise.result ? ' is-done' : ''}`}>
          <span className="mark-check" aria-hidden="true">
            {exercise.result ? <Check size={16} strokeWidth={3} /> : <Save size={16} />}
          </span>
          {pending ? t('common:saving')
            : mode === 'sets' && ticked > 0 ? `${label} · ${t('sets.count', { count: ticked })}` : label}
        </button>
      </fieldset>
      {message && <p role="status" className="mark-message">{message}</p>}
    </form>
  );
}
