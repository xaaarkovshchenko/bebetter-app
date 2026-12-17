import { useTranslation } from 'react-i18next';

// Auswahl der Mahlzeit (Frühstück, Mittag, Snack, Abend)
export default function SlotChips({ value, onChange, slots, labels }) {
  const { t } = useTranslation('nutrition');
  return (
    <div className="slot-chips" role="radiogroup" aria-label={t('review.meal')}>
      {slots.map(s => (
        <button key={s} type="button" role="radio" aria-checked={value === s}
          className={`sort-chip${value === s ? ' is-active' : ''}`} onClick={() => onChange(s)}>
          {labels[s]}
        </button>
      ))}
    </div>
  );
}
