import { useEffect, useRef } from 'react';
import { X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import ExerciseProgress from './ExerciseProgress.jsx';

// Statistik einer Übung (Verlauf, Veränderung, Verbrannt) als Fenster, z. B. aus den Bestleistungen
export default function RecordStatsModal({ record, close }) {
  const dialog = useRef(null);
  const { t } = useTranslation('training');

  useEffect(() => {
    const el = dialog.current;
    const opener = document.activeElement;
    if (!el.open) el.showModal();
    return () => {
      if (el.open) el.close();
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
    };
  }, []);

  const today = new Date().toLocaleDateString('sv-SE');   // lokales Datum als JJJJ-MM-TT
  return (
    <dialog ref={dialog} className="exercise-modal stats-modal" onCancel={close} aria-labelledby="record-stats-title">
      <div className="modal-head">
        <h2 id="record-stats-title">{record.name || record.exerciseId}</h2>
        <button type="button" className="icon-button" onClick={close} aria-label={t('common:close')}>
          <X size={20} aria-hidden="true" />
        </button>
      </div>
      <ExerciseProgress exercise={{ exerciseId: record.exerciseId, loadType: record.loadType }} today={today} />
    </dialog>
  );
}
