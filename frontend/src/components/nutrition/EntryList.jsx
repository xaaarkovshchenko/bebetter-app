import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Camera, ChevronDown, Download, Pencil, Sparkles, Trash2 } from 'lucide-react';
import i18n, { tMessage } from '../../i18n/index.js';
import { deleteLogEntry } from '../../api/nutrition.js';
import { formatNumber, locale } from '../../utils/locale.js';
import { SLOT_LABELS } from '../../utils/nutrition.js';
import { fileSlug, saveImage } from '../../utils/photo.js';

const SOURCE_ICONS = { photo: Camera, plan: Sparkles, manual: Pencil };
const timeOf = iso => (iso ? new Date(iso).toLocaleTimeString(locale(), { hour: '2-digit', minute: '2-digit' }) : '');

// Heute gegessen: schlichte Liste mit Bild, Name, kcal und Uhrzeit. Ein Tipp öffnet Mahlzeit, Makros und Löschen.
export default function EntryList({ today, authorized, refresh, readOnly }) {
  const { t } = useTranslation('nutrition');
  const [open, setOpen] = useState(null);
  const [error, setError] = useState('');

  async function remove(id) {
    setError('');
    try {
      await deleteLogEntry(authorized, id);
      setOpen(null);
      await refresh();
    } catch (e) {
      setError(tMessage(e.message));
    }
  }

  return (
    <section className="nutrition-diary" aria-label={t('diary.aria')}>
      <h2 className="section-title">{readOnly ? t('diary.titleDay') : t('diary.title')}
        <small>{t('diary.count', { count: today.entries.length })}</small></h2>
      {error && <p role="alert" className="form-errors">{error}</p>}
      {today.entries.length === 0 && <p className="detail-empty">{readOnly ? t('diary.emptyDay') : t('diary.empty')}</p>}
      <ul className="diary-list">
        {today.entries.map(entry => {
          const Icon = SOURCE_ICONS[entry.source] ?? Pencil;
          const m = entry.macros;
          const expanded = open === entry.id;
          return (
            <li key={entry.id} className="card diary-entry">
              <button type="button" className="diary-row" aria-expanded={expanded} onClick={() => setOpen(expanded ? null : entry.id)}>
                <span className="entry-image">
                  {entry.image ? <img src={entry.image} alt="" loading="lazy" /> : <Icon size={20} aria-hidden="true" />}
                </span>
                <strong className="diary-name">{entry.description}</strong>
                <span className="diary-kcal"><strong>{formatNumber(m.kcal)} {t('common:kcal')}</strong><small>{timeOf(entry.createdAt)}</small></span>
                <ChevronDown size={16} aria-hidden="true" className="summary-chevron" />
              </button>
              {expanded && (
                <div className="diary-details">
                  <p className="macro-chips">
                    <span className="chip-protein">{t('diary.chipProtein', { value: formatNumber(m.proteinG) })}</span>
                    <span className="chip-carbs">{t('diary.chipCarbs', { value: formatNumber(m.carbsG) })}</span>
                    <span className="chip-fat">{t('diary.chipFat', { value: formatNumber(m.fatG) })}</span>
                  </p>
                  <p className="training-sub">
                    {entry.slot ? `${SLOT_LABELS[entry.slot]} · ` : ''}{i18n.t(`nutrition:source.${entry.source}`)}
                  </p>
                  <div className="diary-actions">
                    {entry.image && (
                      <button type="button" className="btn-secondary" onClick={() => saveImage(entry.image, `bebetter-${fileSlug(entry.description)}.jpg`)}>
                        <Download size={16} aria-hidden="true" /> {t('diary.saveImage')}</button>
                    )}
                    {!readOnly && (
                      <button type="button" className="btn-secondary" aria-label={t('diary.delete', { name: entry.description })}
                        onClick={() => remove(entry.id)}><Trash2 size={16} aria-hidden="true" /> {t('diary.remove')}</button>
                    )}
                  </div>
                </div>
              )}
            </li>
          );
        })}
      </ul>
    </section>
  );
}
