import { useEffect, useRef } from 'react';
import { X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import ExerciseProgress from './ExerciseProgress.jsx';
import { muscleGroupName } from '../utils/planSummary.js';

// Heutiges Datum als JJJJ-MM-TT in Ortszeit (nicht UTC)
function localToday() {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
}

// Statistik einer Übung als Fenster (Bestleistungen → Übung anklicken)
export default function ExerciseStatsModal({ record, close }) {
  const { t } = useTranslation('records');
  const dialog = useRef(null);

  useEffect(() => {
    const el = dialog.current;
    const opener = document.activeElement; // Hierhin kehrt der Fokus beim Schließen zurück
    if (!el.open) el.showModal();
    return () => {
      if (el.open) el.close();
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
    };
  }, []);

  const exercise = { exerciseId: record.exerciseId, loadType: record.loadType };

  return (
    <dialog ref={dialog} className="exercise-modal stats-modal" onCancel={close}
      onClick={e => { if (e.target === dialog.current) close(); }} aria-labelledby="stats-title">
      <div className="modal-head">
        <div>
          <h2 id="stats-title">{record.name || record.exerciseId}</h2>
          {record.muscleGroup && <p className="ex-subtitle">{muscleGroupName(record.muscleGroup)}</p>}
        </div>
        <button type="button" className="icon-button" onClick={close} aria-label={t('common:close')}>
          <X size={20} aria-hidden="true" />
        </button>
      </div>
      <ExerciseProgress exercise={exercise} today={localToday()} />
    </dialog>
  );
}
