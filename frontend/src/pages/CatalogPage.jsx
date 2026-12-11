import { useCallback, useEffect, useMemo, useState } from 'react';
import { CircleCheck, RotateCcw, Star } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { loadCatalog } from '../api/plan.js';
import { muscleGroupName } from '../utils/planSummary.js';
import {
  EMPTY_FILTER, EQUIPMENT_LABELS, PANEL_KEYS, activeFilterCount, filterCatalog, groupByMuscle,
} from '../utils/catalogFilter.js';
import CatalogModal from '../components/CatalogModal.jsx';
import FavoriteButton from '../components/FavoriteButton.jsx';
import StillImage from '../components/StillImage.jsx';
import MuscleChips from '../components/MuscleChips.jsx';
import SearchBar from '../components/SearchBar.jsx';

function CatalogCard({ item, open, reload }) {
  return (
    <li className={`catalog-card${item.fits ? '' : ' is-unavailable'}`}>
      <FavoriteButton exerciseId={item.exerciseId} favorite={item.favorite} label={item.name}
        onChanged={reload} />
      <button type="button" className="catalog-open" onClick={() => open(item)}>
        <StillImage url={item.imageUrl} />
        <span className="catalog-name">{item.name}</span>
        <span className="catalog-meta">
          {EQUIPMENT_LABELS[item.equipment] || item.equipment}
          {item.advancedOnly && ' · advanced'}
          {item.inToday && ' · in today\'s training'}
        </span>
      </button>
    </li>
  );
}

// Übungskatalog mit Suche und Filtern
export default function CatalogPage() {
  const { authorized } = useAuth();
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
          <h1 className="training-title">Exercise catalog</h1>
          <p className="training-sub">All exercises by muscle group. Tap an exercise for the
            animation, instructions and your suggested weight.</p>
        </div>
      </header>

      <section className="catalog-filters" aria-label="Filters">
        <SearchBar value={filter.query} onChange={v => set('query', v)}
          placeholder="Search exercise (e.g. bench press, squat ...)"
          filterOpen={panel} onToggleFilter={() => setPanel(o => !o)}
          activeFilters={activeFilterCount(filter, PANEL_KEYS)} />
        {panel && (
          <div className="filter-panel">
            <OptionGroup label="Equipment" value={filter.equipment} onChange={v => set('equipment', v)}
              options={[['all', 'All'], ...Object.entries(EQUIPMENT_LABELS)]} />
            <OptionGroup label="Level" value={filter.level} onChange={v => set('level', v)}
              options={[['all', 'All levels'], ['beginner', 'Beginner friendly'], ['advanced', 'Advanced only']]} />
            <div className="option-group">
              <span className="option-label">Show</span>
              <div className="option-chips">
                <button type="button" aria-pressed={filter.favoritesOnly}
                  className={`option-chip${filter.favoritesOnly ? ' is-active' : ''}`}
                  onClick={() => set('favoritesOnly', !filter.favoritesOnly)}>
                  <Star size={16} aria-hidden="true" /> Favorites only
                </button>
                <button type="button" aria-pressed={filter.fitsOnly}
                  className={`option-chip${filter.fitsOnly ? ' is-active' : ''}`}
                  onClick={() => set('fitsOnly', !filter.fitsOnly)}>
                  <CircleCheck size={16} aria-hidden="true" /> Fits my equipment
                </button>
              </div>
            </div>
            {activeFilterCount(filter, PANEL_KEYS) > 0 && (
              <button type="button" className="filter-reset"
                onClick={() => setFilter(f => ({ ...EMPTY_FILTER, category: f.category, query: f.query }))}>
                <RotateCcw size={15} aria-hidden="true" /> Reset filters
              </button>
            )}
          </div>
        )}
        <MuscleChips value={filter.category} onChange={v => set('category', v)} />
      </section>

      {items === null && !error && <p role="status">Loading exercises...</p>}
      {error && <p role="alert" className="form-errors">{error}</p>}
      {items && (
        <p className="catalog-count" role="status">{shown.length} of {items.length} exercises</p>
      )}
      {items && shown.length === 0 && <p className="detail-empty">No exercise matches these filters.</p>}
      {groupByMuscle(shown).map(([group, list]) => (
        <section key={group} className="catalog-group">
          <h2>{muscleGroupName(group)}</h2>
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
