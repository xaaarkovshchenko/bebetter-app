import { useEffect, useRef, useState } from 'react';
import { CalendarPlus, Dumbbell, Target, Trophy, User, X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { useAuth } from '../context/AuthContext.jsx';
import { putIntoToday } from '../api/plan.js';
import { loadText, muscleGroupName, resultText } from '../utils/planSummary.js';
import { equipmentName } from '../utils/catalogFilter.js';
import { Instructions } from './ExerciseModal.jsx';
import FavoriteButton from './FavoriteButton.jsx';

// Details einer Katalogübung: GIF, Anleitung, persönlicher Vorschlag, Tausch ins heutige Training
export default function CatalogModal({ item, close, onChanged }) {
  const dialog = useRef(null);
  const { authorized } = useAuth();
  const { t } = useTranslation('catalog');
  const [broken, setBroken] = useState(false);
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

  async function addToToday() {
    setPending(true);
    setMessage('');
    try {
      const data = await putIntoToday(authorized, item.exerciseId);
      setMessage(data.message);
      await onChanged?.();
    } catch (e) {
      setMessage(e.message);
    } finally {
      setPending(false);
    }
  }

  const hasImage = item.imageUrl && !broken;
  return (
    <dialog ref={dialog} className="exercise-modal" onCancel={close} aria-labelledby="catalog-title">
      <div className="modal-head">
        <h2 id="catalog-title">{item.name}</h2>
        <div className="modal-head-actions">
          <FavoriteButton exerciseId={item.exerciseId} favorite={item.favorite} label={item.name}
            onChanged={onChanged} className="favorite-star--inline" />
          <button type="button" className="icon-button" onClick={close} aria-label={t('common:close')}>
            <X size={20} aria-hidden="true" />
          </button>
        </div>
      </div>
      <ul className="modal-facts catalog-facts">
        <li><User size={20} aria-hidden="true" /><span>{t('modal.muscleGroup')}:</span> {muscleGroupName(item.muscleGroup)}</li>
        <li><Dumbbell size={20} aria-hidden="true" className="icon-dumbbell" /><span>{t('modal.equipment')}:</span> {equipmentName(item.equipment)}
          {item.advancedOnly && ` · ${t('advanced')}`}</li>
        <li><Target size={20} aria-hidden="true" /><span>{t('modal.suggestion')}:</span> {item.fits
          ? `${item.repTarget} ${t('training:repsShort')} · ${loadText(item.weight, item.loadType) || t('training:load.bodyweight')}`
          : t(item.locked ? 'modal.locked' : 'modal.notForYou')}</li>
        {item.best && (
          <li><Trophy size={20} aria-hidden="true" /><span>{t('modal.best')}:</span> {resultText(item.best, item.loadType)}
            {item.last && ` · ${t('modal.last', { result: resultText(item.last, item.loadType) })}`}</li>
        )}
      </ul>
      <div className={`modal-media${hasImage ? '' : ' is-empty'}`}>
        {hasImage
          ? <img src={item.imageUrl} alt={item.name} onError={() => setBroken(true)} />
          : <p>{t('modal.noImage')}</p>}
      </div>
      <Instructions steps={item.instructions} />
      {message && <p role="status" className="mark-message">{tMessage(message)}</p>}
      <div className="modal-foot">
        {item.inToday && <p className="catalog-today-note">{t('modal.alreadyToday')}</p>}
        {item.today && (
          <button type="button" className="btn-primary" onClick={addToToday} disabled={pending}>
            <CalendarPlus size={16} aria-hidden="true" />
            {` ${t('modal.useToday', { name: item.today.name || t('modal.currentExercise') })}`}
          </button>
        )}
        <button type="button" className="btn-secondary" onClick={close}>{t('common:close')}</button>
      </div>
    </dialog>
  );
}
