import { useCallback, useEffect, useMemo, useState } from 'react';
import { Dumbbell, Search } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { loadCatalog } from '../api/plan.js';
import { MUSCLE_GROUPS, muscleGroupName } from '../utils/planSummary.js';
import {
  EMPTY_FILTER, EQUIPMENT_LABELS, activeFilterCount, filterCatalog, groupByMuscle,
} from '../utils/catalogFilter.js';
import CatalogModal from '../components/CatalogModal.jsx';
import FavoriteButton from '../components/FavoriteButton.jsx';

function CatalogCard({ item, open, reload }) {
  const [broken, setBroken] = useState(false);
  return (
    <li className={`catalog-card${item.fits ? '' : ' is-unavailable'}`}>
      <FavoriteButton exerciseId={item.exerciseId} favorite={item.favorite} label={item.name}
        onChanged={reload} />
      <button type="button" className="catalog-open" onClick={() => open(item)}>
        <span className="catalog-media">
          {item.imageUrl && !broken
            ? <img src={item.imageUrl} alt="" loading="lazy" onError={() => setBroken(true)} />
            : <Dumbbell size={28} aria-hidden="true" className="icon-dumbbell" />}
        </span>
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

      <section className="panel catalog-filters" aria-label="Filters">
        <label className="catalog-search">
          <Search size={16} aria-hidden="true" />
          <input type="search" placeholder="Search exercises" value={filter.query}
            onChange={e => set('query', e.target.value)} aria-label="Search exercises" />
        </label>
        <select value={filter.group} onChange={e => set('group', e.target.value)} aria-label="Muscle group">
          <option value="all">All muscle groups</option>
          {Object.keys(MUSCLE_GROUPS).map(g => <option key={g} value={g}>{muscleGroupName(g)}</option>)}
        </select>
        <select value={filter.equipment} onChange={e => set('equipment', e.target.value)} aria-label="Equipment">
          <option value="all">All equipment</option>
          {Object.entries(EQUIPMENT_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
        </select>
        <select value={filter.level} onChange={e => set('level', e.target.value)} aria-label="Level">
          <option value="all">All levels</option>
          <option value="beginner">Beginner friendly</option>
          <option value="advanced">Advanced only</option>
        </select>
        <label className="catalog-check">
          <input type="checkbox" checked={filter.favoritesOnly}
            onChange={e => set('favoritesOnly', e.target.checked)} /> Favorites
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
