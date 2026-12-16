import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Bot } from 'lucide-react';
import {
  ACTIVITIES, ALLERGENS, DIETS, EMPTY_ANSWERS, MEAL_COUNTS, QUESTIONS, answerText, dislikesError,
} from '../utils/nutrition.js';

// Der KI-Assistent stellt zuerst selbst die vorbereiteten Fragen, die er für einen Plan braucht.
// needsConsent: zuerst der einmalige Hinweis zur Datennutzung durch Gemini.
export default function NutritionAssistant({ needsConsent, initial, onConsent, onFinish, onCancel, busy, error }) {
  const { t } = useTranslation('nutrition');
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
    <section className="card assistant" aria-label={t('assistant.aria')}>
      {/* KI-Kennzeichnung (EU AI Act Art. 50): klar sagen, dass hier eine KI antwortet */}
      <p className="ai-note"><span className="ai-badge">{t('legal:ai.badge')}</span> {t('legal:ai.assistant')}</p>
      <ol className="chat" aria-live="polite">
        <Bubble>
          {t('assistant.intro')}
        </Bubble>

        {!consented && (
          <Bubble>
            <strong>{t('assistant.consentTitle')}</strong> {t('assistant.consentBody')}
            <div className="chat-actions">
              <button type="button" className="btn-primary" disabled={busy} onClick={agree}>{t('assistant.agree')}</button>
              <button type="button" className="btn-secondary" disabled={busy} onClick={onCancel}>{t('assistant.notNow')}</button>
            </div>
          </Bubble>
        )}

        {consented && QUESTIONS.slice(0, step + 1).map((q, i) => (
          <li key={q.key} className="chat-pair">
            <Bubble as="div">{q.text}</Bubble>
            {i < step && (
              <div className="chat-answer">
                <span>{answerText(q.key, answers)}</span>
                <button type="button" className="link-like" onClick={() => setStep(i)}>{t('assistant.change')}</button>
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
                <div className="option-chips" role="group" aria-label={t('assistant.allergies')}>
                  {ALLERGENS.map(a => (
                    <button key={a.value} type="button" aria-pressed={answers.allergies.includes(a.value)}
                      className={`sort-chip${answers.allergies.includes(a.value) ? ' is-active' : ''}`}
                      onClick={() => toggleAllergy(a.value)}>{a.label}</button>
                  ))}
                </div>
                <button type="button" className="btn-primary" onClick={next}>
                  {answers.allergies.length ? t('assistant.continue') : t('assistant.noneContinue')}
                </button>
              </>
            )}
            {QUESTIONS[step].key === 'dislikes' && (
              <form className="chat-form" onSubmit={submitDislikes} noValidate>
                <label className="sr-only" htmlFor="dislikes">{t('assistant.dislikesLabel')}</label>
                <input id="dislikes" value={draft} maxLength={200} placeholder={t('assistant.dislikesPlaceholder')}
                  aria-invalid={draftError ? 'true' : undefined} onChange={e => setDraft(e.target.value)} />
                <button type="submit" className="btn-primary">{draft.trim() ? t('assistant.continue') : t('assistant.skip')}</button>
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
            {t('assistant.thanks')}
            <div className="chat-actions">
              <button type="button" className="btn-primary" disabled={busy}
                onClick={() => onFinish(answers)}>{busy ? t('common:saving') : t('assistant.save')}</button>
              {onCancel && initial && (
                <button type="button" className="btn-secondary" disabled={busy} onClick={onCancel}>{t('common:cancel')}</button>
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
