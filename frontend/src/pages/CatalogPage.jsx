import { useCallback, useEffect, useMemo, useState } from 'react';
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
            <label>
              <span>Equipment</span>
              <select value={filter.equipment} onChange={e => set('equipment', e.target.value)}>
                <option value="all">All equipment</option>
                {Object.entries(EQUIPMENT_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
              </select>
            </label>
            <label>
              <span>Level</span>
              <select value={filter.level} onChange={e => set('level', e.target.value)}>
                <option value="all">All levels</option>
                <option value="beginner">Beginner friendly</option>
                <option value="advanced">Advanced only</option>
              </select>
            </label>
            <label className="catalog-check">
              <input type="checkbox" checked={filter.favoritesOnly}
                onChange={e => set('favoritesOnly', e.target.checked)} /> Favorites only
            </label>
            <label className="catalog-check">
              <input type="checkbox" checked={filter.fitsOnly}
                onChange={e => set('fitsOnly', e.target.checked)} /> Fits my equipment
            </label>
            {activeFilterCount(filter) > 0 && (
              <button type="button" className="link-action" onClick={() => setFilter(EMPTY_FILTER)}>
                Reset filters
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
