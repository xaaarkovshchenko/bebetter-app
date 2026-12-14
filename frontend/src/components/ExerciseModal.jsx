import { useEffect, useRef, useState } from 'react';
import { Dumbbell, Target, User, X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { muscleGroupName } from '../utils/planSummary.js';
import { equipmentName } from '../utils/catalogFilter.js';

// Ausführungsschritte aus ExerciseDB (englisch)
export function Instructions({ steps }) {
  const { t } = useTranslation('training');
  if (!steps?.length) return null;
  return (
    <section className="modal-instructions">
      <h3>{t('exercise.howTo')}</h3>
      <ol>{steps.map((step, i) => <li key={i}>{step}</li>)}</ol>
    </section>
  );
}

// KI-Log Nr. 27
// Natives dialog: Schließen per Button oder Escape
export default function ExerciseModal({ exercise, close }) {
  const { t } = useTranslation('training');
  const dialog = useRef(null);
  const [broken, setBroken] = useState(false);

  useEffect(() => {
    const el = dialog.current;
    const opener = document.activeElement; // Hierhin kehrt der Fokus beim Schließen zurück
    if (!el.open) el.showModal();
    return () => {
      if (el.open) el.close();
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
    };
  }, []);

  const hasImage = exercise.imageUrl && !broken;

  return (
    <dialog ref={dialog} className="exercise-modal" onCancel={close} aria-labelledby="exercise-title">
      <div className="modal-head">
        <h2 id="exercise-title">{exercise.name || t('modal.unavailable')}</h2>
        <button type="button" className="icon-button" onClick={close} aria-label={t('common:close')}>
          <X size={20} aria-hidden="true" />
        </button>
      </div>
      <ul className="modal-facts">
        <li><User size={20} aria-hidden="true" /><span>{t('exercise.muscleGroup')}:</span> {muscleGroupName(exercise.bodyPart)}</li>
        <li><Target size={20} aria-hidden="true" /><span>{t('modal.weightMeans')}:</span> {t(`modal.load.${['TOTAL', 'PER_HAND', 'ASSISTED', 'BODYWEIGHT'].includes(exercise.loadType) ? exercise.loadType : 'TOTAL'}`)}</li>
        <li><Dumbbell size={20} aria-hidden="true" className="icon-dumbbell" /><span>{t('exercise.equipment')}:</span> {equipmentName(exercise.equipment) || <span>{t('exercise.notAvailable')}</span>}</li>
      </ul>
      <div className={`modal-media${hasImage ? '' : ' is-empty'}`}>
        {hasImage
          ? <img src={exercise.imageUrl} alt={exercise.name || t('exercise.fallbackShort')}
              onError={() => setBroken(true)} />
          : <p>{t('modal.noImage')}</p>}
      </div>
      <Instructions steps={exercise.instructions} />
      <div className="modal-foot">
        <button type="button" className="btn-primary" onClick={close}>{t('common:close')}</button>
      </div>
    </dialog>
  );
}