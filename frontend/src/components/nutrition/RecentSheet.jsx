import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Plus } from 'lucide-react';
import { tMessage } from '../../i18n/index.js';
import { addLogEntry, loadRecent } from '../../api/nutrition.js';
import { formatNumber } from '../../utils/locale.js';
import { macroLine } from '../../utils/nutrition.js';
import Sheet from './Sheet.jsx';

// „Zuletzt gegessen“: ein früheres Gericht mit einem Tipp wieder eintragen
export default function RecentSheet({ authorized, onClose, onSaved }) {
  const { t } = useTranslation('nutrition');
  const [items, setItems] = useState(null);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    loadRecent(authorized).then(setItems).catch(e => { setItems([]); setError(tMessage(e.message)); });
  }, [authorized]);

  async function add(item) {
    setBusyId(item.id);
    setError('');
    try {
      const m = item.macros;
      await addLogEntry(authorized, { description: item.description, kcal: m.kcal, protein: m.proteinG,
        carbs: m.carbsG, fat: m.fatG });
      onSaved();
    } catch (e) {
      setError(tMessage(e.message));
      setBusyId(null);
    }
  }

  return (
    <Sheet title={t('recent.title')} onClose={onClose}>
      {!items && <p role="status">{t('common:loading')}</p>}
      {items?.length === 0 && !error && <p className="detail-empty">{t('recent.empty')}</p>}
      {error && <p role="alert" className="form-errors">{error}</p>}
      <ul className="recent-list">
        {items?.map(item => (
          <li key={item.id}>
            <button type="button" className="recent-item" disabled={busyId !== null} onClick={() => add(item)}
              aria-label={t('recent.add', { name: item.description })}>
              <span><strong>{item.description}</strong><small>{macroLine(item.macros)}</small></span>
              <span className="recent-kcal">{formatNumber(item.macros.kcal)} {t('common:kcal')}</span>
              <Plus size={18} aria-hidden="true" />
            </button>
          </li>
        ))}
      </ul>
    </Sheet>
  );
}
