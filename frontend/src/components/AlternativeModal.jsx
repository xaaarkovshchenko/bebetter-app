import { useEffect, useRef, useState } from 'react';
import { Repeat, Star, X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { useAuth } from '../context/AuthContext.jsx';
import { usePlan } from '../context/PlanContext.jsx';
import { loadAlternatives, swapExercise } from '../api/plan.js';
import { loadText, muscleGroupName, resultText } from '../utils/planSummary.js';

// Alternative Übung derselben Muskelgruppe wählen (nur vor dem Eintrag eines Ergebnisses)
export default function AlternativeModal({ exercise, close }) {
  const dialog = useRef(null);
  const { authorized } = useAuth();
  const { refresh } = usePlan();
  const { t } = useTranslation('training');
  const [list, setList] = useState(null);
  const [message, setMessage] = useState('');
  const [pending, setPending] = useState(false);

  useEffect(() => {
    const el = dialog.current;
    const opener = document.activeElement;
    if (!el.open) el.showModal();
    return () => {
      if (el.open) el.close();
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
    };
  }, []);

  useEffect(() => {
    let active = true;
    loadAlternatives(authorized, exercise.planExerciseId)
      .then(data => { if (active) setList(data); })
      .catch(e => { if (active) setMessage(e.message); });
    return () => { active = false; };
  }, [authorized, exercise.planExerciseId]);

  async function choose(id) {
    setPending(true);
    setMessage('');
    try {
      await swapExercise(authorized, exercise.planExerciseId, id);
      await refresh(true);
      close();
    } catch (e) {
      setMessage(e.message);
      setPending(false);
    }
  }

  return (
    <dialog ref={dialog} className="exercise-modal" onCancel={close} aria-labelledby="alt-title">
      <div className="modal-head">
        <h2 id="alt-title">{t('alt.title', { group: muscleGroupName(exercise.bodyPart) })}</h2>
        <button type="button" className="icon-button" onClick={close} aria-label={t('common:close')}>
          <X size={20} aria-hidden="true" />
        </button>
      </div>
      {list === null && !message && <p role="status">{t('alt.loading')}</p>}
      {message && <p role="alert" className="mark-message">{tMessage(message)}</p>}
      {list && list.length === 0 && <p>{t('alt.none')}</p>}
      {list && list.length > 0 && (
        <ul className="alternative-list">
          {list.map(a => (
            <li key={a.exerciseId}>
              {a.imageUrl
                ? <img className="alternative-thumb" src={a.imageUrl} alt="" loading="lazy" />
                : <span className="alternative-thumb" aria-hidden="true" />}
              <div>
                <strong>
                  {a.favorite && <Star size={14} aria-label={t('alt.favorite')} className="alternative-favorite" fill="currentColor" />}
                  {a.name}
                </strong>
                <span className="exercise-meta">
                  {a.repTarget} {t('repsShort')} · {loadText(a.weight, a.loadType)}
                  {a.best && ` · ${t('alt.best', { result: resultText(a.best, a.loadType) })}`}
                </span>
              </div>
              <button type="button" className="btn-primary" disabled={pending}
                onClick={() => choose(a.exerciseId)}>
                <Repeat size={16} aria-hidden="true" /> {t('alt.use')}
              </button>
            </li>
          ))}
        </ul>
      )}
    </dialog>
  );
}
