import { useEffect, useRef, useState } from 'react';
import { X } from 'lucide-react';
import { profileErrors, profileBody } from '../utils/validation.js';
import { fromUnit, toUnit } from '../utils/units.js';
import FormErrors from './FormErrors.jsx';
import { FIELD_LABELS } from './ProfileFields.jsx';

const DAYS = [['MON', 'Mon'], ['TUE', 'Tue'], ['WED', 'Wed'], ['THU', 'Thu'], ['FRI', 'Fri'], ['SAT', 'Sat'], ['SUN', 'Sun']];
const CHOICES = {
  gender: [['male', 'Male'], ['female', 'Female'], ['diverse', 'Diverse']],
  goal: [['muscle_gain', 'Muscle gain'], ['fat_loss', 'Fat loss'], ['health', 'Health']],
  fitnessLevel: [['beginner', 'Beginner'], ['advanced', 'Advanced']],
  equipment: [['gym', 'Gym'], ['home', 'Home (dumbbells)'], ['bodyweight', 'Bodyweight only']],
};

function Chips({ name, label, value, change }) {
  return (
    <fieldset className="edit-field">
      <legend>{label}</legend>
      <div className="option-chips">
        {CHOICES[name].map(([v, text]) => (
          <button key={v} type="button" className={`option-chip${value === v ? ' is-active' : ''}`}
            aria-pressed={value === v} onClick={() => change(name, v)}>{text}</button>
        ))}
      </div>
    </fieldset>
  );
}

/** Fenster „Edit data“: Werte als Chips statt Auswahllisten; Gewicht in der gewählten Einheit. */
export default function EditDataDialog({ initial, units, nextPlanFrom, save, close }) {
  const dialog = useRef(null);
  const [form, setForm] = useState({ ...initial, weight: String(toUnit(initial.weight, units) ?? '') });
  const [confirmed, setConfirmed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [fields, setFields] = useState({});

  useEffect(() => {
    const el = dialog.current;
    const opener = document.activeElement;
    if (!el.open) el.showModal();
    return () => {
      if (el.open) el.close();
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
    };
  }, []);

  function change(name, value) {
    setForm(f => ({ ...f, [name]: value }));
    setConfirmed(false);
  }

  function toggleDay(day) {
    change('trainingDays', form.trainingDays.includes(day)
      ? form.trainingDays.filter(d => d !== day) : [...form.trainingDays, day]);
  }

  async function submit(e) {
    e.preventDefault();
    setMessage('');
    const kg = fromUnit(form.weight, units);
    const values = { ...form, weight: kg == null ? form.weight : String(kg) };
    const errors = profileErrors(values);
    if (errors.weight && units === 'lb') errors.weight = 'Weight: 66 to 551 lb, at most one decimal place.';
    setFields(errors);
    if (Object.keys(errors).length) return;
    if (!confirmed) {
      setMessage('Please confirm that plan changes apply from next week.');
      return;
    }
    setBusy(true);
    try {
      await save(profileBody(values));
      close();
    } catch (error) {
      setMessage(error.message);
      setFields(error.fields || {});
      setBusy(false);
    }
  }

  return (
    <dialog ref={dialog} className="exercise-modal edit-modal" onCancel={close} aria-labelledby="edit-title">
      <form onSubmit={submit} noValidate>
        <div className="modal-head">
          <h2 id="edit-title">Edit my data</h2>
          <button type="button" className="icon-button" onClick={close} aria-label="Close"><X size={20} aria-hidden="true" /></button>
        </div>
        <fieldset className="edit-body" disabled={busy}>
          <FormErrors message={message} fields={fields} labels={FIELD_LABELS} />
          <div className="edit-numbers">
            <label>Age (years)
              <input inputMode="numeric" value={form.age} aria-invalid={Boolean(fields.age)}
                onChange={e => change('age', e.target.value)} />
            </label>
            <label>Height (cm)
              <input inputMode="numeric" value={form.height} aria-invalid={Boolean(fields.height)}
                onChange={e => change('height', e.target.value)} />
            </label>
            <label>Weight ({units})
              <input inputMode="decimal" value={form.weight} aria-invalid={Boolean(fields.weight)}
                onChange={e => change('weight', e.target.value)} />
            </label>
          </div>
          <Chips name="gender" label="Gender" value={form.gender} change={change} />
          <Chips name="goal" label="Goal" value={form.goal} change={change} />
          <Chips name="fitnessLevel" label="Fitness level" value={form.fitnessLevel} change={change} />
          <Chips name="equipment" label="Equipment" value={form.equipment} change={change} />
          <fieldset className="edit-field">
            <legend>Training days <small>exactly three, with a rest day in between</small></legend>
            <div className="option-chips">
              {DAYS.map(([d, text]) => (
                <button key={d} type="button" className={`option-chip${form.trainingDays.includes(d) ? ' is-active' : ''}`}
                  aria-pressed={form.trainingDays.includes(d)} onClick={() => toggleDay(d)}>{text}</button>
              ))}
            </div>
          </fieldset>
          <p className="dash-muted">Your calorie target uses the new values right away. Goal, level, training days,
            equipment and body data change your training plan from next week; the current week stays as it is.</p>
          {nextPlanFrom && <p className="dash-muted">New plan already scheduled from {nextPlanFrom}.</p>}
          <label>
            <input type="checkbox" checked={confirmed} onChange={e => setConfirmed(e.target.checked)} />
            I understand when the changes take effect.
          </label>
        </fieldset>
        <div className="modal-foot">
          <button type="button" className="btn-secondary" onClick={close}>Cancel</button>
          <button type="submit" className="btn-primary" disabled={busy}>{busy ? 'Saving...' : 'Save changes'}</button>
        </div>
      </form>
    </dialog>
  );
}
