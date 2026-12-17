import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../../i18n/index.js';
import { addLogEntry } from '../../api/nutrition.js';
import { SLOT_ORDER, SLOT_LABELS, parseManualEntry, slotForHour } from '../../utils/nutrition.js';
import Sheet from './Sheet.jsx';
import SlotChips from './SlotChips.jsx';

const EMPTY = { description: '', kcal: '', protein: '', carbs: '', fat: '' };

// Essen von Hand eintragen („Als Text“)
export default function ManualSheet({ authorized, onClose, onSaved }) {
  const { t } = useTranslation('nutrition');
  const [form, setForm] = useState(EMPTY);
  const [slot, setSlot] = useState(slotForHour(new Date().getHours()));
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function add(e) {
    e.preventDefault();
    const parsed = parseManualEntry(form);
    setErrors(parsed.errors ?? {});
    if (parsed.errors) return;
    setBusy(true);
    setError('');
    try {
      await addLogEntry(authorized, { ...parsed.value, slot });
      onSaved();
    } catch (err) {
      setErrors(err.fields ?? {});
      setError(tMessage(err.message));
    } finally {
      setBusy(false);
    }
  }

  const field = (key, label, props = {}) => (
    <label className={`diary-field diary-${key}`}>
      <span>{label}</span>
      <input value={form[key]} aria-invalid={errors[key] ? 'true' : undefined}
        onChange={e => setForm(f => ({ ...f, [key]: e.target.value }))} {...props} />
      {errors[key] && <small role="alert">{errors[key]}</small>}
    </label>
  );

  return (
    <Sheet title={t('diary.manual')} onClose={onClose}>
      <form className="diary-form" onSubmit={add} noValidate>
        {field('description', t('diary.what'), { maxLength: 120, placeholder: t('diary.placeholder'), autoFocus: true })}
        <div className="diary-numbers">
          {field('kcal', t('common:kcal'), { inputMode: 'numeric' })}
          {field('protein', t('diary.protein'), { inputMode: 'numeric' })}
          {field('carbs', t('diary.carbs'), { inputMode: 'numeric' })}
          {field('fat', t('diary.fat'), { inputMode: 'numeric' })}
        </div>
        <SlotChips value={slot} onChange={setSlot} slots={SLOT_ORDER} labels={SLOT_LABELS} />
        <button type="submit" className="btn-primary" disabled={busy}>{t('diary.add')}</button>
        {error && <p role="alert" className="form-errors">{error}</p>}
      </form>
    </Sheet>
  );
}
