import { useEffect, useMemo, useState } from 'react';
import { ChevronRight, Trophy } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { formatNumber, unitLabel } from '../utils/locale.js';
import { useAuth } from '../context/AuthContext.jsx';
import { loadRecords } from '../api/plan.js';
import { muscleGroupName, resultText, shortDate } from '../utils/planSummary.js';
import { RECORD_MODE, headlineRecord, otherRecord } from '../utils/recordMode.js';
import { inCategory, matchesQuery, sortRecords } from '../utils/catalogFilter.js';
import MuscleChips from '../components/MuscleChips.jsx';
import SearchBar from '../components/SearchBar.jsx';
import StillImage from '../components/StillImage.jsx';
import RecordStatsModal from '../components/RecordStatsModal.jsx';

const SORTS = ['most', 'recent', 'name'];

// Persönliche Bestleistungen je Übung (und das zuletzt eingetragene Ergebnis)
export default function RecordsPage() {
  const { authorized } = useAuth();
  const { t } = useTranslation('records');
  const [records, setRecords] = useState(null);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState('all');
  const [sort, setSort] = useState('most');
  const [selected, setSelected] = useState(null);   // Übung, deren Statistik offen ist

  useEffect(() => {
    let active = true;
    loadRecords(authorized)
      .then(data => { if (active) setRecords(data); })
      .catch(e => { if (active) setError(e.message); });
    return () => { active = false; };
  }, [authorized]);

  const shown = useMemo(() => sortRecords(
    (records ?? []).filter(r => matchesQuery(`${r.name ?? r.exerciseId} ${r.nameEn ?? ''}`, query)
      && inCategory(r.muscleGroup, category)), sort), [records, query, category, sort]);

  return (
    <div className="records">
      <header className="training-header">
        <div>
          <h1 className="training-title">{t('title')}</h1>
          <p className="training-sub">{t(`intro.${RECORD_MODE}`)}</p>
        </div>
      </header>

      {records && records.length > 0 && (
        <section className="catalog-filters" aria-label={t('catalog:filters')}>
          <SearchBar value={query} onChange={setQuery} placeholder={t('search')} />
          <MuscleChips value={category} onChange={setCategory} />
          <div className="records-sort" role="radiogroup" aria-label={t('sort.label')}>
            {SORTS.map(s => (
              <button key={s} type="button" role="radio" aria-checked={sort === s}
                className={`sort-chip${sort === s ? ' is-active' : ''}`} onClick={() => setSort(s)}>
                {t(`sort.${s}`)}
              </button>
            ))}
          </div>
        </section>
      )}

      {records === null && !error && <p role="status">{t('loading')}</p>}
      {error && <p role="alert" className="form-errors">{tMessage(error)}</p>}
      {records && records.length === 0 && (
        <p className="detail-empty">{t('empty')}</p>
      )}
      {records && records.length > 0 && shown.length === 0 && (
        <p className="detail-empty">{t('catalog:noMatch')}</p>
      )}
      <ul className="records-grid">
        {shown.map(r => <RecordCard key={r.exerciseId} record={r} open={() => setSelected(r)} />)}
      </ul>
      {selected && <RecordStatsModal record={selected} close={() => setSelected(null)} />}
    </div>
  );
}

// Eine Übung: Bild, großer Rekord (Gewicht betont), darunter Zusatzinfos
function RecordCard({ record: r, open }) {
  const { t } = useTranslation('records');
  const main = headlineRecord(r);
  const other = otherRecord(r);
  const weighted = main?.weight != null && r.loadType !== 'BODYWEIGHT';
  return (
    <li className="record-card is-clickable" onClick={open}>
      <StillImage url={r.imageUrl} />
      <div className="record-body">
        <button type="button" className="records-name records-name-btn" aria-label={t('openStats', { name: r.name || r.exerciseId })}>
          {r.name || r.exerciseId}<ChevronRight size={18} aria-hidden="true" />
        </button>
        <span className="catalog-meta">{muscleGroupName(r.muscleGroup)}
          {' · '}{t('trainings', { count: r.trainings })}</span>
        <div className="record-main" aria-label={t('recordLabel', { result: resultText(main, r.loadType) })}>
          <Trophy size={20} aria-hidden="true" />
          {weighted ? (
            <>
              <span className="record-weight">{formatNumber(Number(main.weight))}<small> {unitLabel('kg')}</small></span>
              <span className="record-reps">
                {r.loadType === 'ASSISTED' && `${t('assistance')} `}× {main.reps}
              </span>
            </>
          ) : (
            <span className="record-weight">{main.reps}<small> {t('training:repsShort')}</small></span>
          )}
          <span className="record-date">{shortDate(main.date)}</span>
        </div>
        {other && <span className="record-extra">{t(`other.${other.label === 'Heaviest' ? 'heaviest' : 'bestSet'}`)}: {resultText(other.result, r.loadType)}
          {' · '}{shortDate(other.result.date)}</span>}
        <span className="records-last">{t('last')}: {resultText(r.last, r.loadType)}
          {r.last?.date && <small> · {shortDate(r.last.date)}</small>}</span>
      </div>
    </li>
  );
}
