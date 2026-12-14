import { useState } from 'react';
import { Search } from 'lucide-react';
import { cleanQuery, MAX_QUERY_LENGTH, photoErrorMessage } from '../utils/photos.js';

// Namensnennung für Creative-Commons-Fotos (Openverse): Fotograf → Quelle, Lizenz → Lizenztext.
// Ältere Bilder ohne Lizenzangabe stammen von Pixabay.
export function PhotoCredit({ image }) {
  if (!image) return null;
  const author = image.sourceUrl
    ? <a href={image.sourceUrl} target="_blank" rel="noreferrer">{image.photographer || 'Unknown'}</a>
    : (image.photographer || 'Unknown');
  if (!image.license) {
    return <>Photo by {author} on <a href="https://pixabay.com" target="_blank" rel="noreferrer">Pixabay</a></>;
  }
  return (
    <>
      Photo: {author},{' '}
      {image.licenseUrl
        ? <a href={image.licenseUrl} target="_blank" rel="noreferrer">{image.license}</a>
        : image.license}
      {' '}via <a href="https://openverse.org" target="_blank" rel="noreferrer">Openverse</a>
    </>
  );
}

// Fotosuche (Openverse über den Ernährungsdienst). Sucht nur auf Knopfdruck.
// search(query) liefert Treffer, onSelect(hit) übernimmt einen (async, Fehler werden angezeigt).
// Treffer zeigen das Openverse-Vorschaubild; übernommene Bilder speichert der Dienst selbst.
export default function PhotoSearch({ initialQuery = '', search, onSelect }) {
  const [query, setQuery] = useState(initialQuery);
  const [hits, setHits] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState('');

  async function submit(event) {
    event.preventDefault();
    const q = cleanQuery(query);
    if (!q || busy) return;
    setBusy('search');
    setError('');
    try {
      setHits(await search(q));
    } catch (e) {
      setHits(null);
      setError(photoErrorMessage(e));
    } finally {
      setBusy('');
    }
  }

  async function pick(hit) {
    if (busy) return;
    setBusy(hit.id);
    setError('');
    try {
      await onSelect(hit);
    } catch (e) {
      setError(photoErrorMessage(e));
    } finally {
      setBusy('');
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
        <button type="submit" className="btn-primary" disabled={Boolean(busy) || !cleanQuery(query)}>
          {busy === 'search' ? 'Searching…' : 'Search'}
        </button>
      </form>
      {error && <p role="alert" className="form-errors">{error}</p>}
      {hits && hits.length === 0 && <p className="photo-search-note">No photos found.</p>}
      {hits && hits.length > 0 && (
        <>
          <ul className="photo-grid">
            {hits.map(hit => (
              <li key={hit.id}>
                <figure className="photo-hit">
                  <button type="button" className="photo-pick" onClick={() => pick(hit)} disabled={Boolean(busy)}
                    aria-label={`Use photo by ${hit.photographer}`}>
                    <img src={hit.thumbnail} alt="" loading="lazy" />
                    {busy === hit.id && <span className="photo-saving">Saving…</span>}
                  </button>
                  <figcaption><PhotoCredit image={hit} /></figcaption>
                </figure>
              </li>
            ))}
          </ul>
          <p className="photo-search-note">
            Creative Commons photos found with <a href="https://openverse.org" target="_blank" rel="noreferrer">Openverse</a>
          </p>
        </>
      )}
    </section>
  );
}
