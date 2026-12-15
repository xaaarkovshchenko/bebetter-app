import { useCallback, useEffect, useMemo, useState } from 'react';
import { CircleCheck, RotateCcw, Star } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { useAuth } from '../context/AuthContext.jsx';
import { loadCatalog } from '../api/plan.js';
import { MuscleIcon } from '../components/MuscleChips.jsx';
import { muscleGroupName } from '../utils/planSummary.js';
import {
  EMPTY_FILTER, EQUIPMENT_LABELS, PANEL_KEYS, activeFilterCount, equipmentName, filterCatalog, groupByMuscle,
} from '../utils/catalogFilter.js';
import CatalogModal from '../components/CatalogModal.jsx';
import FavoriteButton from '../components/FavoriteButton.jsx';
import StillImage from '../components/StillImage.jsx';
import MuscleChips from '../components/MuscleChips.jsx';
import SearchBar from '../components/SearchBar.jsx';

function CatalogCard({ item, open, reload }) {
  const { t } = useTranslation('catalog');
  return (
    <li className={`catalog-card${item.fits ? '' : ' is-unavailable'}${item.locked ? ' is-locked' : ''}`}>
      <FavoriteButton exerciseId={item.exerciseId} favorite={item.favorite} label={item.name}
        onChanged={reload} />
      <button type="button" className="catalog-open" onClick={() => open(item)}>
        <StillImage url={item.imageUrl} />
        <span className="catalog-name">{item.name}</span>
        <span className="catalog-meta">
          {equipmentName(item.equipment)}
          {item.advancedOnly && ` · ${item.locked ? t('locked') : t('advanced')}`}
          {item.inToday && ` · ${t('inToday')}`}
        </span>
      </button>
    </li>
  );
}

// Übungskatalog mit Suche und Filtern
// Muskelgruppe des Katalogs → Symbol (Farbe über data-muscle im CSS)
const GROUP_ICON = {
  quads: 'legs', glutes_hamstrings: 'legs', chest: 'chest', back: 'back',
  shoulders: 'shoulders', biceps: 'arms', triceps: 'arms', core: 'core',
};

export default function CatalogPage() {
  const { authorized } = useAuth();
  const { t } = useTranslation('catalog');
  const [items, setItems] = useState(null);
  const [error, setError] = useState('');
  const [filter, setFilter] = useState(EMPTY_FILTER);
  const [selected, setSelected] = useState(null);
  const [panel, setPanel] = useState(false);

  const reload = useCallback(async () => {
    try {
      const data = await loadCatalog(authorized);
      setItems(data);
      setSelected(current => current && (data.find(i => i.exerciseId === current.exerciseId) ?? null));
    } catch (e) {
      setError(e.message);
    }
  }, [authorized]);

  useEffect(() => { reload(); }, [reload]);

  const shown = useMemo(() => filterCatalog(items, filter), [items, filter]);
  const set = (key, value) => setFilter(f => ({ ...f, [key]: value }));

  return (
    <div className="catalog">
      <header className="training-header">
        <div>
          <h1 className="training-title">{t('title')}</h1>
          <p className="training-sub">{t('intro')}</p>
        </div>
      </header>

      <section className="catalog-filters" aria-label={t('filters')}>
        <SearchBar value={filter.query} onChange={v => set('query', v)}
          placeholder={t('search')}
          filterOpen={panel} onToggleFilter={() => setPanel(o => !o)}
          activeFilters={activeFilterCount(filter, PANEL_KEYS)} />
        {panel && (
          <div className="filter-panel">
            <OptionGroup label={t('equipment')} value={filter.equipment} onChange={v => set('equipment', v)}
              options={[['all', t('all')], ...Object.keys(EQUIPMENT_LABELS).map(k => [k, equipmentName(k)])]} />
            <OptionGroup label={t('level')} value={filter.level} onChange={v => set('level', v)}
              options={[['all', t('levels.all')], ['beginner', t('levels.beginner')], ['advanced', t('levels.advanced')]]} />
            <div className="option-group">
              <span className="option-label">{t('show')}</span>
              <div className="option-chips">
                <button type="button" aria-pressed={filter.favoritesOnly}
                  className={`option-chip${filter.favoritesOnly ? ' is-active' : ''}`}
                  onClick={() => set('favoritesOnly', !filter.favoritesOnly)}>
                  <Star size={16} aria-hidden="true" /> {t('favoritesOnly')}
                </button>
                <button type="button" aria-pressed={filter.fitsOnly}
                  className={`option-chip${filter.fitsOnly ? ' is-active' : ''}`}
                  onClick={() => set('fitsOnly', !filter.fitsOnly)}>
                  <CircleCheck size={16} aria-hidden="true" /> {t('fitsOnly')}
                </button>
              </div>
            </div>
            {activeFilterCount(filter, PANEL_KEYS) > 0 && (
              <button type="button" className="filter-reset"
                onClick={() => setFilter(f => ({ ...EMPTY_FILTER, category: f.category, query: f.query }))}>
                <RotateCcw size={15} aria-hidden="true" /> {t('reset')}
              </button>
            )}
          </div>
        )}
        <MuscleChips value={filter.category} onChange={v => set('category', v)} />
      </section>

      {items === null && !error && <p role="status">{t('loading')}</p>}
      {error && <p role="alert" className="form-errors">{tMessage(error)}</p>}
      {items && (
        <p className="catalog-count" role="status">{t('count', { shown: shown.length, total: items.length })}</p>
      )}
      {items && shown.length === 0 && <p className="detail-empty">{t('noMatch')}</p>}
      {groupByMuscle(shown).map(([group, list]) => (
        <section key={group} className="catalog-group">
          <h2 className="catalog-group-title">
            <span className="group-icon" data-muscle={GROUP_ICON[group] ?? 'all'}><MuscleIcon name={GROUP_ICON[group] ?? 'all'} /></span>
            {muscleGroupName(group)}
          </h2>
          <ul className="catalog-grid">
            {list.map(item => (
              <CatalogCard key={item.exerciseId} item={item} open={setSelected} reload={reload} />
            ))}
          </ul>
        </section>
      ))}
      {selected && <CatalogModal item={selected} close={() => setSelected(null)} onChanged={reload} />}
    </div>
  );
}

// Auswahl als Chips (ersetzt native Selects im Filterfeld)
function OptionGroup({ label, value, onChange, options }) {
  return (
    <div className="option-group" role="radiogroup" aria-label={label}>
      <span className="option-label">{label}</span>
      <div className="option-chips">
        {options.map(([key, text]) => (
          <button key={key} type="button" role="radio" aria-checked={value === key}
            className={`option-chip${value === key ? ' is-active' : ''}`} onClick={() => onChange(key)}>
            {text}
          </button>
        ))}
      </div>
    </div>
  );
}
