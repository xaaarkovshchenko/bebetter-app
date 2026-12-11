import { useEffect, useMemo, useState } from 'react';
import { Trophy } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { loadRecords } from '../api/plan.js';
import { muscleGroupName, resultText, shortDate } from '../utils/planSummary.js';
import { inCategory, matchesQuery, sortRecords } from '../utils/catalogFilter.js';
import MuscleChips from '../components/MuscleChips.jsx';
import SearchBar from '../components/SearchBar.jsx';
import StillImage from '../components/StillImage.jsx';

const SORTS = [
  { key: 'most', label: 'Most trained' },
  { key: 'recent', label: 'Recently trained' },
  { key: 'name', label: 'Name A–Z' },
];

// Persönliche Bestleistungen je Übung (und das zuletzt eingetragene Ergebnis)
export default function RecordsPage() {
  const { authorized } = useAuth();
  const [records, setRecords] = useState(null);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState('all');
  const [sort, setSort] = useState('most');

  useEffect(() => {
    let active = true;
    loadRecords(authorized)
      .then(data => { if (active) setRecords(data); })
      .catch(e => { if (active) setError(e.message); });
    return () => { active = false; };
  }, [authorized]);

  const shown = useMemo(() => sortRecords(
    (records ?? []).filter(r => matchesQuery(r.name ?? r.exerciseId, query)
      && inCategory(r.muscleGroup, category)), sort), [records, query, category, sort]);

  return (
    <div className="records">
      <header className="training-header">
        <div>
          <h1 className="training-title">Personal bests</h1>
          <p className="training-sub">Your best set per exercise, compared with
            weight × (1 + reps ÷ 30). Bodyweight exercises: most repetitions.</p>
        </div>
      </header>

      {records && records.length > 0 && (
        <section className="catalog-filters" aria-label="Filters">
          <SearchBar value={query} onChange={setQuery} placeholder="Search your exercises" />
          <MuscleChips value={category} onChange={setCategory} />
          <div className="records-sort" role="radiogroup" aria-label="Sort">
            {SORTS.map(s => (
              <button key={s.key} type="button" role="radio" aria-checked={sort === s.key}
                className={`sort-chip${sort === s.key ? ' is-active' : ''}`} onClick={() => setSort(s.key)}>
                {s.label}
              </button>
            ))}
          </div>
        </section>
      )}

      {records === null && !error && <p role="status">Loading results...</p>}
      {error && <p role="alert" className="form-errors">{error}</p>}
      {records && records.length === 0 && (
        <p className="detail-empty">No results yet. Enter your best set after each exercise
          and your personal bests will appear here.</p>
      )}
      {records && records.length > 0 && shown.length === 0 && (
        <p className="detail-empty">No exercise matches these filters.</p>
      )}
      <ul className="records-grid">
        {shown.map(r => (
          <li key={r.exerciseId} className="record-card">
            <StillImage url={r.imageUrl} />
            <div className="record-body">
              <span className="records-name">{r.name || r.exerciseId}</span>
              <span className="catalog-meta">{muscleGroupName(r.muscleGroup)}
                {' · '}{r.trainings === 1 ? '1 training' : `${r.trainings} trainings`}</span>
              <span className="records-best">
                <Trophy size={14} aria-hidden="true" /> {resultText(r.best, r.loadType)}
                <small> · {shortDate(r.best.date)}</small>
              </span>
              <span className="records-last">Last: {resultText(r.last, r.loadType)}
                {r.last?.date && <small> · {shortDate(r.last.date)}</small>}</span>
            </div>
          </li>
        ))}
      </ul>
    </div>
  );
}
