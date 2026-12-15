import { useEffect, useMemo, useRef, useState } from 'react';
import { Plus, X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { useAuth } from '../context/AuthContext.jsx';
import { usePlan } from '../context/PlanContext.jsx';
import { addExercise, loadCatalog } from '../api/plan.js';
import { EMPTY_FILTER, filterCatalog } from '../utils/catalogFilter.js';
import { loadText } from '../utils/planSummary.js';
import MuscleChips from './MuscleChips.jsx';
import SearchBar from './SearchBar.jsx';

const LIMIT = 40; // so viele Übungen zeigt die Liste auf einmal

// Eigene Übung zu einem Tagesprogramm hinzufügen: nur Übungen, die zu Profil und Ausstattung passen
export default function AddExerciseModal({ session, close }) {
  const dialog = useRef(null);
  const { authorized } = useAuth();
  const { refresh } = usePlan();
  const { t } = useTranslation('training');
  const [items, setItems] = useState(null);
  const [filter, setFilter] = useState(EMPTY_FILTER);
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
    loadCatalog(authorized)
      .then(data => { if (active) setItems(data); })
      .catch(e => { if (active) setMessage(e.message); });
    return () => { active = false; };
  }, [authorized]);

  const inSession = useMemo(() => new Set((session.exercises ?? []).map(e => e.exerciseId)), [session]);
  const shown = useMemo(
    () => filterCatalog((items ?? []).filter(i => i.fits && !inSession.has(i.exerciseId)), filter),
    [items, inSession, filter],
  );

  async function choose(id) {
    setPending(true);
    setMessage('');
    try {
      await addExercise(authorized, session.sessionId, id);
      await refresh(true);
      close();
    } catch (e) {
      setMessage(e.message);
      setPending(false);
    }
  }

  return (
    <dialog ref={dialog} className="exercise-modal add-exercise-modal" onCancel={close} aria-labelledby="add-title">
      <div className="modal-head">
        <h2 id="add-title">{t('add.title')}</h2>
        <button type="button" className="icon-button" onClick={close} aria-label={t('common:close')}>
          <X size={20} aria-hidden="true" />
        </button>
      </div>
      <div className="add-exercise-filter">
        <SearchBar value={filter.query} placeholder={t('add.search')}
          onChange={query => setFilter(f => ({ ...f, query }))} />
        <MuscleChips value={filter.category} onChange={category => setFilter(f => ({ ...f, category }))} />
      </div>
      {items === null && !message && <p role="status">{t('add.loading')}</p>}
      {message && <p role="alert" className="mark-message">{tMessage(message)}</p>}
      {items && shown.length === 0 && <p>{t('add.none')}</p>}
      {shown.length > 0 && (
        <ul className="alternative-list">
          {shown.slice(0, LIMIT).map(a => (
            <li key={a.exerciseId}>
              {a.imageUrl
                ? <img className="alternative-thumb" src={a.imageUrl} alt="" loading="lazy" />
                : <span className="alternative-thumb" aria-hidden="true" />}
              <div>
                <strong>{a.name}</strong>
                <span className="exercise-meta">
                  {a.repTarget} {t('repsShort')} · {loadText(a.weight, a.loadType)}
                </span>
              </div>
              <button type="button" className="btn-primary add-exercise-btn" disabled={pending}
                onClick={() => choose(a.exerciseId)} aria-label={`${t('add.use')}: ${a.name}`}>
                <Plus size={18} aria-hidden="true" /> <span className="add-label">{t('add.use')}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {shown.length > LIMIT && <p className="exercise-meta add-exercise-more">{t('add.more', { count: LIMIT })}</p>}
    </dialog>
  );
}
