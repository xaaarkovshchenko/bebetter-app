import { useCallback, useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import i18n, { tMessage } from '../i18n/index.js';
import { formatNumber } from '../utils/locale.js';
import { Link } from 'react-router-dom';
import { Camera, Check, ChevronDown, Download, Lightbulb, Pencil, Plus, RefreshCw, Sparkles, Trash2 } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import NutritionAssistant from '../components/NutritionAssistant.jsx';
import { fileSlug, saveImage } from '../utils/photo.js';
import PhotoCapture from '../components/PhotoCapture.jsx';
import PhotoCredit from '../components/PhotoCredit.jsx';
import {
  addLogEntry, createPlan, deleteLogEntry, giveAiConsent, loadNutritionStatus, loadToday, markEaten,
  savePreferences,
} from '../api/nutrition.js';
import { GOAL_LABELS, SLOT_LABELS, mealTimes, macroLine, parseManualEntry, percent, toAnswers, usageText } from '../utils/nutrition.js';
import CountUp from '../components/CountUp.jsx';

// Ernährung: zuerst fragt der Assistent, danach Tagesziel, Plan und Tagebuch
export default function NutritionPage() {
  const { t } = useTranslation('nutrition');
  const { authorized } = useAuth();
  const [status, setStatus] = useState(null);
  const [today, setToday] = useState(null);
  const [error, setError] = useState('');
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [assistantError, setAssistantError] = useState('');

  const refresh = useCallback(async () => {
    try {
      const s = await loadNutritionStatus(authorized);
      setStatus(s);
      if (s.consentGiven && s.preferences) setToday(await loadToday(authorized));
      setError('');
    } catch (e) {
      setError(e.message);
    }
  }, [authorized]);

  useEffect(() => { refresh(); }, [refresh]);

  async function consent() {
    setBusy(true);
    try {
      const s = await giveAiConsent(authorized);
      setStatus(s);
      // Neue Fassung des Hinweises bei bestehenden Antworten: direkt zum Tag
      if (s.preferences) setToday(await loadToday(authorized));
      setAssistantError('');
      return true;
    } catch (e) {
      setAssistantError(tMessage(e.message));
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function finish(answers) {
    setBusy(true);
    try {
      await savePreferences(authorized, answers);
      setEditing(false);
      setAssistantError('');
      await refresh();
    } catch (e) {
      setAssistantError(tMessage(e.fields?.dislikes ?? e.fields?.mealsPerDay ?? e.message));
    } finally {
      setBusy(false);
    }
  }

  if (error) {
    return (
      <div className="nutrition">
        <Header />
        <p role="alert" className="form-errors">{tMessage(error)}
          {error.includes('profile') && <> <Link to="/profile">{t('page.openProfile')}</Link></>}</p>
      </div>
    );
  }
  if (!status) return <div className="nutrition"><Header /><p role="status">{t('common:loading')}</p></div>;

  const needsAssistant = !status.consentGiven || !status.preferences || editing;
  return (
    <div className="nutrition">
      <Header onEdit={!needsAssistant ? () => setEditing(true) : null} />
      {needsAssistant && (
        <NutritionAssistant needsConsent={!status.consentGiven} initial={status.preferences ? toAnswers(status.preferences) : null}
          onConsent={consent} onFinish={finish} busy={busy} error={assistantError}
          onCancel={status.preferences ? () => setEditing(false) : () => window.history.back()} />
      )}
      {!needsAssistant && !today && <p role="status">{t('page.loadingDay')}</p>}
      {!needsAssistant && today && (
        <Day today={today} refresh={refresh} authorized={authorized} />
      )}
    </div>
  );
}

function Header({ onEdit }) {
  const { t } = useTranslation('nutrition');
  return (
    <header className="training-header">
      <div>
        <h1 className="training-title">{t('page.title')}</h1>
        <p className="training-sub">{t('page.sub')}</p>
      </div>
      {onEdit && (
        <button type="button" className="btn-secondary" onClick={onEdit}>
          <Pencil size={16} aria-hidden="true" /> {t('page.edit')}
        </button>
      )}
    </header>
  );
}

function Day({ today, refresh, authorized }) {
  const { t } = useTranslation('nutrition');
  return (
    <>
      <Targets today={today} />
      <PhotoCapture authorized={authorized} usage={today.usage} onSaved={refresh} />
      <Diary today={today} refresh={refresh} authorized={authorized} />
      <details className="meal-ideas">
        <summary>
          <Lightbulb size={18} aria-hidden="true" />
          <span><strong>{t('mealIdeas.title')}</strong><small>{t('mealIdeas.hint')}</small></span>
          <ChevronDown size={18} aria-hidden="true" className="summary-chevron" />
        </summary>
        <PlanSection today={today} refresh={refresh} authorized={authorized} />
      </details>
      <p className="nutrition-note">{t('page.disclaimer')}</p>
    </>
  );
}

function Targets({ today }) {
  const { t: tr } = useTranslation('nutrition');
  const t = today.targets;
  const goal = t.daily;
  const sign = t.goalAdjustmentPercent > 0 ? '+' : '';
  const eaten = today.eaten;
  const [open, setOpen] = useState(false);
  const bars = [
    [tr('macro.protein'), eaten.proteinG, goal.proteinG],
    [tr('macro.carbs'), eaten.carbsG, goal.carbsG],
    [tr('macro.fat'), eaten.fatG, goal.fatG],
  ];
  return (
    <section className="card nutrition-targets" aria-label={tr('targets.aria')}>
      <div className="targets-head">
        <p className="targets-kcal"><strong><CountUp value={eaten.kcal} format={n => formatNumber(Math.round(n))} /></strong> {tr('targets.of', { goal: formatNumber(goal.kcal) })}</p>
        <p className="training-sub">{tr('targets.goal', { goal: GOAL_LABELS[t.goal] ?? t.goal, percent: `${sign}${t.goalAdjustmentPercent}` })}</p>
      </div>
      <Bar value={eaten.kcal} target={goal.kcal} label={tr('targets.calories')} big />
      <div className="macro-bars">
        {bars.map(([label, value, target]) => (
          <div key={label}>
            <p>{label} <span>{value} / {target} {tr('common:gram')}</span></p>
            <Bar value={value} target={target} label={label} />
          </div>
        ))}
      </div>
      <button type="button" className="link-like" aria-expanded={open} onClick={() => setOpen(o => !o)}>
        {tr('targets.howCalc')} <ChevronDown size={14} aria-hidden="true" />
      </button>
      {open && (
        <ul className="targets-explain">
          <li>{tr('targets.explain.bmr', { value: formatNumber(t.bmr) })}</li>
          <li>{tr('targets.explain.activity', { factor: formatNumber(t.activityFactor, { maximumFractionDigits: 3 }), value: formatNumber(t.maintenance) })}</li>
          <li>{tr('targets.explain.adjust', { percent: `${sign}${t.goalAdjustmentPercent}`, kcal: formatNumber(goal.kcal) })}</li>
          <li>{tr('targets.explain.protein', { perKg: formatNumber(t.proteinPerKg, { maximumFractionDigits: 2 }) })}</li>
        </ul>
      )}
    </section>
  );
}

function Bar({ value, target, label, big }) {
  const p = percent(value, target);
  return (
    <div className={`progress${big ? ' progress-big' : ''}`} role="progressbar" aria-label={label}
      aria-valuemin={0} aria-valuemax={100} aria-valuenow={p}>
      <span style={{ width: `${p}%` }} />
    </div>
  );
}

function PlanSection({ today, refresh, authorized }) {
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

  return (
    <section className="nutrition-plan" aria-label={t('plan.aria')}>
      <div className="plan-actions">
        <button type="button" className="btn-primary" disabled={busy || plansLeft === 0} onClick={generate}>
          {plan ? <RefreshCw size={16} aria-hidden="true" /> : <Sparkles size={16} aria-hidden="true" />}
          {' '}{busy ? t('plan.creating') : plan ? t('plan.new') : t('plan.get')}
        </button>
        <span className="usage" aria-live="polite">{usageText(plansLeft, plansPerDay, 'ideas')}</span>
      </div>
      {error && <p role="alert" className="form-errors">{error}</p>}
      {!plan && <p className="detail-empty">{t('plan.empty')}</p>}
      {plan && (
        <>
          <p className="training-sub">{t('plan.total', { macros: macroLine(plan.total) })}</p>
          <ul className="meal-list">
            {plan.meals.map((meal, i) => (
              <MealCard key={meal.id} meal={meal} time={mealTimes(plan.meals)[i]}
                done={doneIds.includes(meal.id)} onEaten={() => eaten(meal)} />
            ))}
          </ul>
        </>
      )}
    </section>
  );
}

function MealCard({ meal, time, done, onEaten }) {
  const { t } = useTranslation('nutrition');
  const [open, setOpen] = useState(false);
  return (
    <li className={`card meal-card${meal.image ? ' has-image' : ''}`}>
      {meal.image && (
        <figure className="meal-image">
          <img src={meal.image.url} alt={t('meal.example', { name: meal.name })} loading="lazy" />
          <button type="button" className="icon-button image-download" aria-label={t('meal.download', { name: meal.name })}
            onClick={() => saveImage(meal.image.url, `bebetter-${fileSlug(meal.name)}.jpg`)}>
            <Download size={18} aria-hidden="true" /></button>
          <figcaption><PhotoCredit image={meal.image} /></figcaption>
        </figure>
      )}
      <div className="meal-main">
      <p className="meal-slot">{SLOT_LABELS[meal.slot] ?? meal.slot}{time && <span className="meal-time"> · {time}</span>}</p>
      <h3>{meal.name}</h3>
      <p className="training-sub">{macroLine(meal.macros)}</p>
      <div className="meal-actions">
        <button type="button" className="btn-secondary" aria-expanded={open} onClick={() => setOpen(o => !o)}>
          {t('meal.recipe')} <ChevronDown size={16} aria-hidden="true" />
        </button>
        <button type="button" className={done ? 'btn-secondary' : 'btn-primary'} disabled={done} onClick={onEaten}>
          <Check size={16} aria-hidden="true" /> {done ? t('meal.added') : t('meal.eat')}
        </button>
      </div>
      {open && (
        <div className="recipe">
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

const EMPTY_FORM = { description: '', kcal: '', protein: '', carbs: '', fat: '' };

function Diary({ today, refresh, authorized }) {
  const { t } = useTranslation('nutrition');
  const [form, setForm] = useState(EMPTY_FORM);
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function add(e) {
    e.preventDefault();
    const parsed = parseManualEntry(form);
    setErrors(parsed.errors ?? {});
    if (parsed.errors) return;
    setBusy(true);
    try {
      await addLogEntry(authorized, parsed.value);
      setForm(EMPTY_FORM);
      setError('');
      await refresh();
    } catch (err) {
      setError(tMessage(err.message));
    } finally {
      setBusy(false);
    }
  }

  async function remove(id) {
    try {
      await deleteLogEntry(authorized, id);
      await refresh();
    } catch (err) {
      setError(tMessage(err.message));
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
    <section className="nutrition-diary" aria-label={t('diary.aria')}>
      <h2 className="section-title">{t('diary.title')}</h2>
      {today.entries.length === 0 && <p className="detail-empty">{t('diary.empty')}</p>}
      <ul className="diary-list">
        {today.entries.map(entry => (
          <li key={entry.id} className="card diary-entry">
            {entry.image
              ? <EntryImage entry={entry} />
              : <SourceIcon source={entry.source} />}
            <div className="diary-text">
              <strong>{entry.description}</strong>
              <p className="training-sub">{macroLine(entry.macros)}</p>
            </div>
            {entry.image && (
              <button type="button" className="icon-button" aria-label={t('meal.download', { name: entry.description })}
                onClick={() => saveImage(entry.image, `bebetter-${fileSlug(entry.description)}.jpg`)}>
                <Download size={18} aria-hidden="true" /></button>
            )}
            <button type="button" className="icon-button" aria-label={t('diary.delete', { name: entry.description })}
              onClick={() => remove(entry.id)}><Trash2 size={18} aria-hidden="true" /></button>
          </li>
        ))}
      </ul>
      <details className="manual-add">
      <summary><Plus size={16} aria-hidden="true" /> {t('diary.manual')}</summary>
      <form className="card diary-form" onSubmit={add} noValidate>
        {field('description', t('diary.what'), { maxLength: 120, placeholder: t('diary.placeholder') })}
        <div className="diary-numbers">
          {field('kcal', t('common:kcal'), { inputMode: 'numeric' })}
          {field('protein', t('diary.protein'), { inputMode: 'numeric' })}
          {field('carbs', t('diary.carbs'), { inputMode: 'numeric' })}
          {field('fat', t('diary.fat'), { inputMode: 'numeric' })}
        </div>
        <button type="submit" className="btn-primary" disabled={busy}>{t('diary.add')}</button>
        {error && <p role="alert" className="form-errors">{error}</p>}
      </form>
      </details>
    </section>
  );
}

const SOURCE_ICONS = { photo: Camera, plan: Sparkles, manual: Pencil };
const SOURCE_TEXT = {
  get photo() { return i18n.t('nutrition:source.photo'); },
  get plan() { return i18n.t('nutrition:source.plan'); },
  get manual() { return i18n.t('nutrition:source.manual'); },
};

// Vorschaubild des eigenen Fotos oder Beispielfoto der Meal idea, mit kleinem Quellen-Symbol
function EntryImage({ entry }) {
  const Icon = SOURCE_ICONS[entry.source] ?? Pencil;
  return (
    <span className="entry-image">
      <img src={entry.image} alt="" loading="lazy" />
      <span className="entry-image-badge" title={SOURCE_TEXT[entry.source]}>
        <Icon size={12} aria-hidden="true" />
        <span className="sr-only">{SOURCE_TEXT[entry.source]}</span>
      </span>
    </span>
  );
}

function SourceIcon({ source }) {
  const Icon = SOURCE_ICONS[source] ?? Pencil;
  return (
    <span className="source-icon" title={SOURCE_TEXT[source]}>
      <Icon size={18} aria-hidden="true" />
      <span className="sr-only">{SOURCE_TEXT[source]}</span>
    </span>
  );
}
