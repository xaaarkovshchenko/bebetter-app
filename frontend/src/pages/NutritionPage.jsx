import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Check, ChevronDown, Pencil, RefreshCw, Sparkles, Trash2 } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import NutritionAssistant from '../components/NutritionAssistant.jsx';
import {
  addLogEntry, createPlan, deleteLogEntry, giveAiConsent, loadNutritionStatus, loadToday, markEaten,
  savePreferences,
} from '../api/nutrition.js';
import { GOAL_LABELS, SLOT_LABELS, macroLine, parseManualEntry, percent, toAnswers, usageText } from '../utils/nutrition.js';

// Ernährung: zuerst fragt der Assistent, danach Tagesziel, Plan und Tagebuch
export default function NutritionPage() {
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
      setStatus(await giveAiConsent(authorized));
      setAssistantError('');
      return true;
    } catch (e) {
      setAssistantError(e.message);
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
      setAssistantError(e.fields?.dislikes ?? e.fields?.mealsPerDay ?? e.message);
    } finally {
      setBusy(false);
    }
  }

  if (error) {
    return (
      <div className="nutrition">
        <Header />
        <p role="alert" className="form-errors">{error}
          {error.includes('profile') && <> <Link to="/profile">Open profile</Link></>}</p>
      </div>
    );
  }
  if (!status) return <div className="nutrition"><Header /><p role="status">Loading...</p></div>;

  const needsAssistant = !status.consentGiven || !status.preferences || editing;
  return (
    <div className="nutrition">
      <Header onEdit={!needsAssistant ? () => setEditing(true) : null} />
      {needsAssistant && (
        <NutritionAssistant needsConsent={!status.consentGiven} initial={status.preferences ? toAnswers(status.preferences) : null}
          onConsent={consent} onFinish={finish} busy={busy} error={assistantError}
          onCancel={status.preferences ? () => setEditing(false) : () => window.history.back()} />
      )}
      {!needsAssistant && !today && <p role="status">Loading your day...</p>}
      {!needsAssistant && today && (
        <Day today={today} refresh={refresh} authorized={authorized} />
      )}
    </div>
  );
}

function Header({ onEdit }) {
  return (
    <header className="training-header">
      <div>
        <h1 className="training-title">Nutrition</h1>
        <p className="training-sub">Daily targets from your profile, meals suggested by AI.</p>
      </div>
      {onEdit && (
        <button type="button" className="btn-secondary" onClick={onEdit}>
          <Pencil size={16} aria-hidden="true" /> Edit answers
        </button>
      )}
    </header>
  );
}

function Day({ today, refresh, authorized }) {
  const [tab, setTab] = useState('plan');
  return (
    <>
      <Targets today={today} />
      <div className="records-sort" role="tablist" aria-label="Nutrition sections">
        {[['plan', 'Plan'], ['diary', `Diary (${today.entries.length})`]].map(([key, label]) => (
          <button key={key} type="button" role="tab" aria-selected={tab === key}
            className={`sort-chip${tab === key ? ' is-active' : ''}`} onClick={() => setTab(key)}>{label}</button>
        ))}
      </div>
      {tab === 'plan' && <PlanSection today={today} refresh={refresh} authorized={authorized} />}
      {tab === 'diary' && <Diary today={today} refresh={refresh} authorized={authorized} />}
      <p className="nutrition-note">Estimates only, not medical advice. With health issues, ask a doctor or dietitian.</p>
    </>
  );
}

function Targets({ today }) {
  const t = today.targets;
  const goal = t.daily;
  const eaten = today.eaten;
  const [open, setOpen] = useState(false);
  const bars = [
    ['Protein', eaten.proteinG, goal.proteinG],
    ['Carbs', eaten.carbsG, goal.carbsG],
    ['Fat', eaten.fatG, goal.fatG],
  ];
  return (
    <section className="card nutrition-targets" aria-label="Today's targets">
      <div className="targets-head">
        <p className="targets-kcal"><strong>{eaten.kcal}</strong> of {goal.kcal} kcal today</p>
        <p className="training-sub">Goal: {GOAL_LABELS[t.goal] ?? t.goal} ({t.goalAdjustmentPercent > 0 ? '+' : ''}{t.goalAdjustmentPercent} %)</p>
      </div>
      <Bar value={eaten.kcal} target={goal.kcal} label="Calories" big />
      <div className="macro-bars">
        {bars.map(([label, value, target]) => (
          <div key={label}>
            <p>{label} <span>{value} / {target} g</span></p>
            <Bar value={value} target={target} label={label} />
          </div>
        ))}
      </div>
      <button type="button" className="link-like" aria-expanded={open} onClick={() => setOpen(o => !o)}>
        How is this calculated? <ChevronDown size={14} aria-hidden="true" />
      </button>
      {open && (
        <ul className="targets-explain">
          <li>Basal metabolic rate (Mifflin-St Jeor): {t.bmr} kcal</li>
          <li>× activity factor {t.activityFactor} (daily life + training days) = {t.maintenance} kcal to maintain</li>
          <li>{t.goalAdjustmentPercent > 0 ? '+' : ''}{t.goalAdjustmentPercent} % for your goal = {goal.kcal} kcal</li>
          <li>Protein {t.proteinPerKg} g per kg body weight, fat 25 % of calories, carbs the rest</li>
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
      setError(e.message);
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
      setError(e.message);
    }
  }

  return (
    <section className="nutrition-plan" aria-label="Meal plan">
      <div className="plan-actions">
        <button type="button" className="btn-primary" disabled={busy || plansLeft === 0} onClick={generate}>
          {plan ? <RefreshCw size={16} aria-hidden="true" /> : <Sparkles size={16} aria-hidden="true" />}
          {busy ? ' Creating...' : plan ? ' New plan' : ' Create today\'s plan'}
        </button>
        <span className="usage" aria-live="polite">{usageText(plansLeft, plansPerDay, 'AI plans')}</span>
      </div>
      {error && <p role="alert" className="form-errors">{error}</p>}
      {!plan && <p className="detail-empty">No plan for today yet. The plan matches your calorie and protein targets.</p>}
      {plan && (
        <>
          <p className="training-sub">Plan total: {macroLine(plan.total)}</p>
          <ul className="meal-list">
            {plan.meals.map(meal => (
              <MealCard key={meal.id} meal={meal} done={doneIds.includes(meal.id)} onEaten={() => eaten(meal)} />
            ))}
          </ul>
        </>
      )}
    </section>
  );
}

function MealCard({ meal, done, onEaten }) {
  const [open, setOpen] = useState(false);
  return (
    <li className="card meal-card">
      <p className="meal-slot">{SLOT_LABELS[meal.slot] ?? meal.slot}</p>
      <h3>{meal.name}</h3>
      <p className="training-sub">{macroLine(meal.macros)}</p>
      <div className="meal-actions">
        <button type="button" className="btn-secondary" aria-expanded={open} onClick={() => setOpen(o => !o)}>
          Recipe <ChevronDown size={16} aria-hidden="true" />
        </button>
        <button type="button" className={done ? 'btn-secondary' : 'btn-primary'} disabled={done} onClick={onEaten}>
          <Check size={16} aria-hidden="true" /> {done ? 'Added to diary' : 'I ate this'}
        </button>
      </div>
      {open && (
        <div className="recipe">
          <ul>
            {meal.ingredients.map(i => <li key={i.name}>{i.grams} g {i.name}</li>)}
          </ul>
          <p>{meal.preparation}</p>
        </div>
      )}
    </li>
  );
}

const EMPTY_FORM = { description: '', kcal: '', protein: '', carbs: '', fat: '' };

function Diary({ today, refresh, authorized }) {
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
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function remove(id) {
    try {
      await deleteLogEntry(authorized, id);
      await refresh();
    } catch (err) {
      setError(err.message);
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
    <section className="nutrition-diary" aria-label="Food diary">
      {today.entries.length === 0 && <p className="detail-empty">Nothing logged today yet.</p>}
      <ul className="diary-list">
        {today.entries.map(entry => (
          <li key={entry.id} className="card diary-entry">
            <div>
              <strong>{entry.description}</strong>
              <p className="training-sub">{macroLine(entry.macros)}</p>
            </div>
            <button type="button" className="icon-button" aria-label={`Delete ${entry.description}`}
              onClick={() => remove(entry.id)}><Trash2 size={18} aria-hidden="true" /></button>
          </li>
        ))}
      </ul>
      <form className="card diary-form" onSubmit={add} noValidate>
        <h3>Add food manually</h3>
        {field('description', 'What did you eat?', { maxLength: 120, placeholder: 'e.g. Protein bar' })}
        <div className="diary-numbers">
          {field('kcal', 'kcal', { inputMode: 'numeric' })}
          {field('protein', 'Protein g', { inputMode: 'numeric' })}
          {field('carbs', 'Carbs g', { inputMode: 'numeric' })}
          {field('fat', 'Fat g', { inputMode: 'numeric' })}
        </div>
        <button type="submit" className="btn-primary" disabled={busy}>Add to diary</button>
        {error && <p role="alert" className="form-errors">{error}</p>}
      </form>
    </section>
  );
}
