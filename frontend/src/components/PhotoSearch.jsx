import { useState } from 'react';
import { Search } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { searchPhotos } from '../api/photos.js';
import { cleanQuery, MAX_QUERY_LENGTH, photoErrorMessage } from '../utils/photos.js';
import PexelsPhoto from './PexelsPhoto.jsx';

// Wiederverwendbare Bildersuche (Pexels). Sucht nur, wenn der Nutzer auf "Search" drückt.
// onSelect(photo) optional: macht die Bilder auswählbar (z. B. als Titelbild).
export default function PhotoSearch({ initialQuery = '', perPage = 12, orientation, onSelect }) {
  const { authorized } = useAuth();
  const [query, setQuery] = useState(initialQuery);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  async function submit(event) {
    event.preventDefault();
    const q = cleanQuery(query);
    if (!q || loading) return;
    setLoading(true);
    setError('');
    try {
      setResult(await searchPhotos(authorized, q, { perPage, orientation }));
    } catch (e) {
      setResult(null);
      setError(photoErrorMessage(e));
    } finally {
      setLoading(false);
    }
  }

  return (
    <section className="photo-search" aria-label="Photo search">
      <form className="search-row" onSubmit={submit} role="search">
        <label className="search-field">
          <Search size={20} aria-hidden="true" />
          <input type="search" value={query} maxLength={MAX_QUERY_LENGTH} placeholder="Search photos"
            aria-label="Search photos" onChange={e => setQuery(e.target.value)} />
        </label>
        <button type="submit" className="btn-primary" disabled={loading || !cleanQuery(query)}>
          {loading ? 'Searching…' : 'Search'}
        </button>
      </form>
      {error && <p role="alert" className="form-errors">{error}</p>}
      {result && result.photos.length === 0 && <p className="photo-search-empty">No photos found.</p>}
      {result && result.photos.length > 0 && (
        <>
          <ul className="photo-grid">
            {result.photos.map(photo => (
              <li key={photo.id}>
                <PexelsPhoto photo={photo} size="small" onPick={onSelect} />
              </li>
            ))}
          </ul>
          <p className="photo-provider">
            Photos provided by <a href={result.providerUrl} target="_blank" rel="noopener noreferrer">Pexels</a>
          </p>
        </>
      )}
    </section>
  );
}
