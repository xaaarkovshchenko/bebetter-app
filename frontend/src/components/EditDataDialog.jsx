import { useEffect, useRef, useState } from 'react';
import { X } from 'lucide-react';
import { profileErrors, profileBody } from '../utils/validation.js';
import FormErrors from './FormErrors.jsx';
import { useTranslation } from 'react-i18next';
import { formatDate } from '../utils/locale.js';

const DAYS = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];
// Werte je Auswahl; die Texte stehen in common.json (z. B. goal.fat_loss, level.beginner)
const CHOICES = {
  gender: ['male', 'female', 'diverse'],
  goal: ['muscle_gain', 'fat_loss', 'health'],
  fitnessLevel: ['beginner', 'advanced'],
  equipment: ['gym', 'home', 'bodyweight'],
};
const TEXT_KEY = { gender: 'gender', goal: 'goal', fitnessLevel: 'level', equipment: 'equipment' };

function Chips({ name, label, value, change }) {
  const { t } = useTranslation();
  return (
    <fieldset className="edit-field">
      <legend>{label}</legend>
      <div className="option-chips">
        {CHOICES[name].map(v => (
          <button key={v} type="button" className={`option-chip${value === v ? ' is-active' : ''}`}
            aria-pressed={value === v} onClick={() => change(name, v)}>{t(`${TEXT_KEY[name]}.${v}`)}</button>
        ))}
      </div>
    </fieldset>
  );
}

/** Fenster „Edit data“: Werte als Chips statt Auswahllisten; Gewicht in der gewählten Einheit. */
// Das Gewicht wird unter „Body weight“ eingetragen und hier unverändert mitgeschickt.
export default function EditDataDialog({ initial, nextPlanFrom, save, close }) {
  const { t } = useTranslation('profile');
  const dialog = useRef(null);
  const [form, setForm] = useState(initial);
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
    const values = form;
    const errors = profileErrors(values);
    setFields(errors);
    if (Object.keys(errors).length) return;
    if (!confirmed) {
      setMessage('Please confirm that plan changes apply from next week.');   // übersetzt in FormErrors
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
          <h2 id="edit-title">{t('edit.title')}</h2>
          <button type="button" className="icon-button" onClick={close} aria-label={t('common:close')}><X size={20} aria-hidden="true" /></button>
        </div>
        <fieldset className="edit-body" disabled={busy}>
          <FormErrors message={message} fields={fields} />
          <div className="edit-numbers">
            <label>{t('common:fields.ageYears')}
              <input inputMode="numeric" value={form.age} aria-invalid={Boolean(fields.age)}
                onChange={e => change('age', e.target.value)} />
            </label>
            <label>{t('common:fields.heightCm')}
              <input inputMode="numeric" value={form.height} aria-invalid={Boolean(fields.height)}
                onChange={e => change('height', e.target.value)} />
            </label>
          </div>
          <Chips name="gender" label={t('common:fields.gender')} value={form.gender} change={change} />
          <Chips name="goal" label={t('common:fields.goal')} value={form.goal} change={change} />
          <Chips name="fitnessLevel" label={t('common:fields.fitnessLevel')} value={form.fitnessLevel} change={change} />
          <Chips name="equipment" label={t('common:fields.equipment')} value={form.equipment} change={change} />
          <fieldset className="edit-field">
            <legend>{t('common:fields.trainingDays')} <small>{t('edit.daysHint')}</small></legend>
            <div className="option-chips">
              {DAYS.map(d => (
                <button key={d} type="button" className={`option-chip${form.trainingDays.includes(d) ? ' is-active' : ''}`}
                  aria-pressed={form.trainingDays.includes(d)} onClick={() => toggleDay(d)}>{t(`common:dayShort.${d}`)}</button>
              ))}
            </div>
          </fieldset>
          <p className="dash-muted">{t('edit.when')}</p>
          {nextPlanFrom && <p className="dash-muted">{t('edit.scheduled', {
            date: formatDate(nextPlanFrom, { day: 'numeric', month: 'short', year: 'numeric' }) })}</p>}
          <label>
            <input type="checkbox" checked={confirmed} onChange={e => setConfirmed(e.target.checked)} />
            {t('edit.confirm')}
          </label>
        </fieldset>
        <div className="modal-foot">
          <button type="button" className="btn-secondary" onClick={close}>{t('common:cancel')}</button>
          <button type="submit" className="btn-primary" disabled={busy}>{busy ? t('common:saving') : t('common:saveChanges')}</button>
        </div>
      </form>
    </dialog>
  );
}
