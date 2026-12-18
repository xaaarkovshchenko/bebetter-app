import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../../i18n/index.js';
import { Check, ChevronDown, Download, RefreshCw, Sparkles } from 'lucide-react';
import { assetUrl } from '../../api/client.js';
import { createPlan, markEaten } from '../../api/nutrition.js';
import { formatNumber } from '../../utils/locale.js';
import { SLOT_LABELS, mealTimes, usageText } from '../../utils/nutrition.js';
import { fileSlug, saveImage } from '../../utils/photo.js';
import PhotoCredit from '../PhotoCredit.jsx';

// Mahlzeitenideen als wischbare Karten (optionaler Vorschlag unter dem Tagebuch)
export default function MealIdeas({ today, refresh, authorized, readOnly }) {
  const { t } = useTranslation('nutrition');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [doneIds, setDoneIds] = useState([]);
  const plan = today.plan;
  const { plansLeft, plansPerDay } = today.usage;

  async function generate() {
    setBusy(true);
    setError('');
    try {
      await createPlan(authorized);
      setDoneIds([]);
      await refresh();
    } catch (e) {
      setError(tMessage(e.message));
    } finally {
      setBusy(false);
    }
  }

  async function eaten(meal) {
    setError('');
    try {
      await markEaten(authorized, plan.id, meal.id);
      setDoneIds(ids => [...ids, meal.id]);
      await refresh();
    } catch (e) {
      setError(tMessage(e.message));
    }
  }

  if (readOnly && !plan) return null;
  return (
    <section className="nutrition-plan" aria-label={t('plan.aria')}>
      <div className="plan-head">
        <h2 className="section-title">{t('mealIdeas.titleDays')}</h2>
        {!readOnly && (
          <button type="button" className="btn-secondary" disabled={busy || plansLeft === 0} onClick={generate}>
            {plan ? <RefreshCw size={16} aria-hidden="true" /> : <Sparkles size={16} aria-hidden="true" />}
            {' '}{busy ? t('plan.creating') : plan ? t('plan.newLeft', { count: plansLeft }) : t('plan.get')}
          </button>
        )}
      </div>
      {!readOnly && plansLeft === 0 && <p className="usage" aria-live="polite">{usageText(plansLeft, plansPerDay, 'ideas')}</p>}
      {error && <p role="alert" className="form-errors">{error}</p>}
      {!plan && <p className="detail-empty">{t('plan.empty')}</p>}
      {plan && (
        <>
          <ul className="meal-list idea-list">
            {plan.meals.map((meal, i) => (
              <MealCard key={meal.id} meal={meal} time={mealTimes(plan.meals)[i]} readOnly={readOnly}
                done={doneIds.includes(meal.id)} onEaten={() => eaten(meal)} />
            ))}
          </ul>
          <p className="idea-credit-note">{t('mealIdeas.credit')}</p>
        </>
      )}
    </section>
  );
}

function MealCard({ meal, time, done, onEaten, readOnly }) {
  const { t } = useTranslation('nutrition');
  const [open, setOpen] = useState(false);
  return (
    <li className={`card meal-card${meal.image ? ' has-image' : ''}`}>
      {meal.image && (
        <figure className="meal-image">
          <img src={assetUrl(meal.image.url)} alt={t('meal.example', { name: meal.name })} loading="lazy" />
          <span className="meal-time-badge">{time}</span>
          <button type="button" className="icon-button image-download" aria-label={t('meal.download', { name: meal.name })}
            onClick={() => saveImage(assetUrl(meal.image.url), `bebetter-${fileSlug(meal.name)}.jpg`)}>
            <Download size={18} aria-hidden="true" /></button>
        </figure>
      )}
      <div className="meal-main">
        <p className="meal-slot">{SLOT_LABELS[meal.slot] ?? meal.slot}{time && !meal.image && <span className="meal-time"> · {time}</span>}</p>
        <h3>{meal.name}</h3>
        <p className="training-sub">{`${formatNumber(meal.macros.kcal)} ${t('common:kcal')} · ${formatNumber(meal.macros.proteinG)} ${t('common:gram')} ${t('macro.protein')}`}</p>
        <div className="meal-actions">
          {!readOnly && (
            <button type="button" className={done ? 'btn-secondary' : 'btn-primary'} disabled={done} onClick={onEaten}>
              <Check size={16} aria-hidden="true" /> {done ? t('meal.added') : t('meal.eat')}
            </button>
          )}
          <button type="button" className="btn-secondary" aria-expanded={open} onClick={() => setOpen(o => !o)}>
            {t('meal.recipe')} <ChevronDown size={16} aria-hidden="true" />
          </button>
        </div>
        {open && (
          <div className="recipe">
            {meal.image && <p className="idea-credit"><PhotoCredit image={meal.image} /></p>}
            <ul>
              {meal.ingredients.map(i => <li key={i.name}>{i.grams} {t('common:gram')} {i.name}</li>)}
            </ul>
            <p>{meal.preparation}</p>
          </div>
        )}
      </div>
    </li>
  );
}
