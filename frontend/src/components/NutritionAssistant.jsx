import { useEffect, useRef, useState } from 'react';
import { Bot } from 'lucide-react';
import {
  ACTIVITIES, ALLERGENS, DIETS, EMPTY_ANSWERS, MEAL_COUNTS, QUESTIONS, answerText, dislikesError,
} from '../utils/nutrition.js';

// Der KI-Assistent stellt zuerst selbst die vorbereiteten Fragen, die er für einen Plan braucht.
// needsConsent: zuerst der einmalige Hinweis zur Datennutzung durch Gemini.
export default function NutritionAssistant({ needsConsent, initial, onConsent, onFinish, onCancel, busy, error }) {
  const [consented, setConsented] = useState(!needsConsent);
  const [step, setStep] = useState(0);
  const [answers, setAnswers] = useState(initial ?? EMPTY_ANSWERS);
  const [draft, setDraft] = useState(initial?.dislikes ?? '');
  const [draftError, setDraftError] = useState('');
  const end = useRef(null);

  useEffect(() => { end.current?.scrollIntoView?.({ block: 'nearest', behavior: 'smooth' }); }, [step, consented]);

  const done = step >= QUESTIONS.length;
  const set = (key, value) => setAnswers(a => ({ ...a, [key]: value }));
  const next = () => setStep(s => s + 1);
  const choose = (key, value) => { set(key, value); next(); };

  async function agree() {
    if (await onConsent()) setConsented(true);
  }

  function toggleAllergy(value) {
    setAnswers(a => ({
      ...a,
      allergies: a.allergies.includes(value) ? a.allergies.filter(x => x !== value) : [...a.allergies, value],
    }));
  }

  function submitDislikes(e) {
    e.preventDefault();
    const problem = dislikesError(draft);
    setDraftError(problem);
    if (!problem) { set('dislikes', draft.trim()); next(); }
  }

  return (
    <section className="card assistant" aria-label="Nutrition assistant">
      <ol className="chat" aria-live="polite">
        <Bubble>
          Hi! I'm your nutrition assistant. Just take a photo of everything you eat and I'll estimate the
          calories and macros. First I need a few answers to set your daily targets. Your age, height, weight,
          goal and training days I already take from your profile.
        </Bubble>

        {!consented && (
          <Bubble>
            <strong>One thing first:</strong> Photo estimates and meal ideas are made with Google Gemini
            (free tier). If Gemini is busy, Groq is used as a backup. Both providers may use what is sent to
            improve their products. Only your answers here, your
            body data, goal and your food photos are sent; never your name or email. BeBetter does not keep your photos: only a small preview of a photo you add
            to your diary is saved, and it is deleted together with the diary entry.
            <div className="chat-actions">
              <button type="button" className="btn-primary" disabled={busy} onClick={agree}>I understand and agree</button>
              <button type="button" className="btn-secondary" disabled={busy} onClick={onCancel}>Not now</button>
            </div>
          </Bubble>
        )}

        {consented && QUESTIONS.slice(0, step + 1).map((q, i) => (
          <li key={q.key} className="chat-pair">
            <Bubble as="div">{q.text}</Bubble>
            {i < step && (
              <div className="chat-answer">
                <span>{answerText(q.key, answers)}</span>
                <button type="button" className="link-like" onClick={() => setStep(i)}>Change</button>
              </div>
            )}
          </li>
        ))}

        {consented && !done && (
          <li className="chat-input">
            {QUESTIONS[step].key === 'diet' && (
              <Options list={DIETS} value={answers.diet} onPick={v => choose('diet', v)} />
            )}
            {QUESTIONS[step].key === 'allergies' && (
              <>
                <div className="option-chips" role="group" aria-label="Allergies">
                  {ALLERGENS.map(a => (
                    <button key={a.value} type="button" aria-pressed={answers.allergies.includes(a.value)}
                      className={`sort-chip${answers.allergies.includes(a.value) ? ' is-active' : ''}`}
                      onClick={() => toggleAllergy(a.value)}>{a.label}</button>
                  ))}
                </div>
                <button type="button" className="btn-primary" onClick={next}>
                  {answers.allergies.length ? 'Continue' : 'None, continue'}
                </button>
              </>
            )}
            {QUESTIONS[step].key === 'dislikes' && (
              <form className="chat-form" onSubmit={submitDislikes} noValidate>
                <label className="sr-only" htmlFor="dislikes">Foods you don't like</label>
                <input id="dislikes" value={draft} maxLength={200} placeholder="e.g. mushrooms, olives"
                  aria-invalid={draftError ? 'true' : undefined} onChange={e => setDraft(e.target.value)} />
                <button type="submit" className="btn-primary">{draft.trim() ? 'Continue' : 'Skip'}</button>
                {draftError && <p role="alert">{draftError}</p>}
              </form>
            )}
            {QUESTIONS[step].key === 'mealsPerDay' && (
              <Options list={MEAL_COUNTS} value={answers.mealsPerDay} onPick={v => choose('mealsPerDay', v)} />
            )}
            {QUESTIONS[step].key === 'dailyActivity' && (
              <Options list={ACTIVITIES} value={answers.dailyActivity} onPick={v => choose('dailyActivity', v)} />
            )}
          </li>
        )}

        {consented && done && (
          <Bubble>
            Thanks, that's all I need. I'll now calculate your daily calories and macros.
            <div className="chat-actions">
              <button type="button" className="btn-primary" disabled={busy}
                onClick={() => onFinish(answers)}>{busy ? 'Saving...' : 'Save and show my targets'}</button>
              {onCancel && initial && (
                <button type="button" className="btn-secondary" disabled={busy} onClick={onCancel}>Cancel</button>
              )}
            </div>
          </Bubble>
        )}
      </ol>
      {error && <p role="alert" className="form-errors">{error}</p>}
      <div ref={end} />
    </section>
  );
}

function Bubble({ children, as: Tag = 'li' }) {
  return (
    <Tag className="chat-bubble">
      <Bot size={18} aria-hidden="true" className="chat-bot" />
      <div>{children}</div>
    </Tag>
  );
}

function Options({ list, value, onPick }) {
  return (
    <div className="option-cards">
      {list.map(o => (
        <button key={o.value} type="button" className={`option-card${value === o.value ? ' is-active' : ''}`}
          onClick={() => onPick(o.value)}>
          <span>{o.label}</span>
          {o.hint && <small>{o.hint}</small>}
        </button>
      ))}
    </div>
  );
}
