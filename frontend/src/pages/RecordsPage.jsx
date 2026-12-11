import { useEffect, useState } from 'react';
import { Trophy } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { loadRecords } from '../api/plan.js';
import { muscleGroupName, resultText, shortDate } from '../utils/planSummary.js';

// Persönliche Bestleistungen je Übung (und das zuletzt eingetragene Ergebnis)
export default function RecordsPage() {
  const { authorized } = useAuth();
  const [records, setRecords] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    loadRecords(authorized)
      .then(data => { if (active) setRecords(data); })
      .catch(e => { if (active) setError(e.message); });
    return () => { active = false; };
  }, [authorized]);

  const groups = {};
  (records ?? []).forEach(r => {
    (groups[r.muscleGroup ?? 'other'] ??= []).push(r);
  });

  return (
    <div className="records">
      <header className="training-header">
        <div>
          <h1 className="training-title">Personal bests</h1>
          <p className="training-sub">Your best set per exercise, compared with
            weight × (1 + reps ÷ 30). Bodyweight exercises: most repetitions.</p>
        </div>
      </header>
      {records === null && !error && <p role="status">Loading results...</p>}
      {error && <p role="alert" className="form-errors">{error}</p>}
      {records && records.length === 0 && (
        <p className="detail-empty">No results yet. Enter your best set after each exercise
          and your personal bests will appear here.</p>
      )}
      {Object.entries(groups).map(([group, list]) => (
        <section key={group} className="panel records-group">
          <h2>{muscleGroupName(group)}</h2>
          <ul>
            {list.map(r => (
              <li key={r.exerciseId}>
                <span className="records-name">{r.name || r.exerciseId}</span>
                <span className="records-best">
                  <Trophy size={14} aria-hidden="true" /> {resultText(r.best, r.loadType)}
                  <small> · {shortDate(r.best.date)}</small>
                </span>
                <span className="records-last">Last: {resultText(r.last, r.loadType)}</span>
              </li>
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}
