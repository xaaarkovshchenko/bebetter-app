import { useEffect, useRef, useState } from 'react';
import { Dumbbell, Target, User, X } from 'lucide-react';
import { muscleGroupName } from '../utils/planSummary.js';

// Ausführungsschritte aus ExerciseDB (englisch)
export function Instructions({ steps }) {
  if (!steps?.length) return null;
  return (
    <section className="modal-instructions">
      <h3>How to do it</h3>
      <ol>{steps.map((step, i) => <li key={i}>{step}</li>)}</ol>
    </section>
  );
}

// KI-Log Nr. 27
// Natives dialog: Schließen per Button oder Escape
export default function ExerciseModal({ exercise, close }) {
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
        <h2 id="exercise-title">{exercise.name || 'Exercise details not available'}</h2>
        <button type="button" className="icon-button" onClick={close} aria-label="Close">
          <X size={20} aria-hidden="true" />
        </button>
      </div>
      <ul className="modal-facts">
        <li><User size={20} aria-hidden="true" /><span>Muscle group:</span> {muscleGroupName(exercise.bodyPart)}</li>
        <li><Target size={20} aria-hidden="true" /><span>Weight means:</span> {{
          TOTAL: 'total weight', PER_HAND: 'per dumbbell / per side',
          ASSISTED: 'assistance (more = easier)', BODYWEIGHT: 'no extra weight',
        }[exercise.loadType] || 'total weight'}</li>
        <li><Dumbbell size={20} aria-hidden="true" className="icon-dumbbell" /><span>Equipment:</span> {exercise.equipment || <span>Not available</span>}</li>
      </ul>
      <div className={`modal-media${hasImage ? '' : ' is-empty'}`}>
        {hasImage
          ? <img src={exercise.imageUrl} alt={exercise.name || 'Exercise'}
              onError={() => setBroken(true)} />
          : <p>No image available.</p>}
      </div>
      <Instructions steps={exercise.instructions} />
      <div className="modal-foot">
        <button type="button" className="btn-primary" onClick={close}>Close</button>
      </div>
    </dialog>
  );
}