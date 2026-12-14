import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Camera, Download, Trash2, X } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { deletePhoto, loadPhoto, loadPhotos, loadWeights } from '../api/body.js';
import { loadAccount } from '../api/account.js';
import { formatWeight } from '../utils/units.js';
import { shortDay, usePhotoUpload } from '../components/BodyCards.jsx';

const longDay = iso => new Date(`${iso}T12:00:00`).toLocaleDateString('en-GB',
  { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' });

// Foto speichern: auf dem Handy über das Teilen-Menü („Bild sichern“), sonst als Datei-Download
async function downloadPhoto(dataUrl, date) {
  const name = `bebetter-progress-${date}.jpg`;
  const touch = typeof window.matchMedia === 'function' && window.matchMedia('(pointer: coarse)').matches;
  if (touch && navigator.canShare) {
    try {
      const blob = await (await fetch(dataUrl)).blob();
      const file = new File([blob], name, { type: 'image/jpeg' });
      if (navigator.canShare({ files: [file] })) {
        await navigator.share({ files: [file] });
        return;
      }
    } catch (e) {
      if (e?.name === 'AbortError') return;   // Nutzer hat das Teilen-Menü geschlossen
    }
  }
  const a = document.createElement('a');
  a.href = dataUrl;
  a.download = name;
  document.body.appendChild(a);
  a.click();
  a.remove();
}

// Großansicht eines Fotos mit Löschen (und Ersetzen, wenn es das Foto von heute ist)
function PhotoViewer({ photo, today, weight, units, replace, remove, close }) {
  const { authorized } = useAuth();
  const dialog = useRef(null);
  const [full, setFull] = useState(null);
  const [confirm, setConfirm] = useState(false);
  const [error, setError] = useState('');
  useEffect(() => {
    const el = dialog.current;
    const opener = document.activeElement;
    if (!el.open) el.showModal();
    return () => {
      if (el.open) el.close();
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
    };
  }, []);
  useEffect(() => {
    let active = true;
    loadPhoto(authorized, photo.date).then(d => { if (active) setFull(d.image); }).catch(e => { if (active) setError(e.message); });
    return () => { active = false; };
  }, [photo.date]);

  return (
    <dialog ref={dialog} className="exercise-modal photo-modal" onCancel={close} aria-labelledby="photo-title">
      <div className="modal-head">
        <div>
          <h2 id="photo-title">{longDay(photo.date)}</h2>
          {weight != null && <p className="stats-sub">{formatWeight(weight, units)}</p>}
        </div>
        <button type="button" className="icon-button" onClick={close} aria-label="Close"><X size={20} aria-hidden="true" /></button>
      </div>
      <div className="photo-large">
        <img src={full || photo.thumbnail} alt={`Progress photo ${longDay(photo.date)}`} />
      </div>
      {error && <p role="alert" className="photo-error">{error}</p>}
      <div className="modal-foot">
        {!confirm ? (
          <>
            <button type="button" className="btn-danger" onClick={() => setConfirm(true)}>
              <Trash2 size={16} aria-hidden="true" />Delete</button>
            <button type="button" className="btn-secondary photo-download" disabled={!full}
              onClick={() => downloadPhoto(full, photo.date)}>
              <Download size={16} aria-hidden="true" />{full ? 'Download' : 'Loading...'}</button>
            {photo.date === today && (
              <button type="button" className="btn-primary" onClick={replace}><Camera size={16} aria-hidden="true" />Replace</button>
            )}
          </>
        ) : (
          <>
            <span className="catalog-today-note">Delete this photo for good?</span>
            <button type="button" className="btn-secondary" onClick={() => setConfirm(false)}>Cancel</button>
            <button type="button" className="btn-danger" onClick={remove}>Delete</button>
          </>
        )}
      </div>
    </dialog>
  );
}

export default function PhotoAlbumPage() {
  const { user, authorized } = useAuth();
  const [data, setData] = useState(null);
  const [weights, setWeights] = useState({});
  const [units, setUnits] = useState('kg');
  const [error, setError] = useState('');
  const [open, setOpen] = useState(null);
  const upload = usePhotoUpload(d => { setData(d); setOpen(null); });

  useEffect(() => {
    loadPhotos(authorized).then(setData).catch(e => setError(e.message));
    loadWeights(authorized).then(w => setWeights(Object.fromEntries(w.entries.map(e => [e.date, e.weight])))).catch(() => {});
    loadAccount(authorized).then(a => setUnits(a.units)).catch(() => {});
  }, [user.userId]);

  async function remove(date) {
    try { setData(await deletePhoto(authorized, date)); setOpen(null); } catch (e) { setError(e.message); }
  }

  const hasToday = data?.photos[0]?.date === data?.today;
  return (
    <div className="dashboard album-page">
      <header className="settings-head">
        <Link className="back-link" to="/profile"><ArrowLeft size={18} aria-hidden="true" />Profile</Link>
        <div className="album-title">
          <h1 className="dash-title">Progress photos</h1>
          <button type="button" className="btn-primary" disabled={upload.busy || !data} onClick={upload.open}>
            <Camera size={18} aria-hidden="true" />{upload.busy ? 'Saving...' : hasToday ? 'Replace today\'s photo' : 'Today\'s photo'}
          </button>
        </div>
        <p className="dash-muted">One photo per day. You can try as often as you like, the last one you pick is kept.
          Only you can see them.</p>
      </header>
      {upload.error && <p role="alert" className="dash-status">{upload.error}</p>}
      {error && <p role="alert" className="dash-status">{error}</p>}
      {!data && !error && <p className="dash-status">Loading...</p>}
      {data && data.photos.length === 0 && (
        <div className="profile-empty album-empty"><strong>No photos yet</strong>
          <p>Your first photo starts the album.</p></div>
      )}
      {data && data.photos.length > 0 && (
        <ul className="album-grid">
          {data.photos.map(p => (
            <li key={p.date}>
              <button type="button" className="photo-tile" onClick={() => setOpen(p)}
                aria-label={`Open photo of ${longDay(p.date)}`}>
                <img src={p.thumbnail} alt="" />
                <span className="photo-date">{shortDay(p.date)}{weights[p.date] != null
                  ? ` · ${formatWeight(weights[p.date], units)}` : ''}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {data && data.photos.length > 0 && (
        <p className="chart-note album-note">Tap a photo to view it large or delete it. Today's photo can be replaced.
          The weight shows only if you logged one that day.</p>
      )}
      {open && (
        <PhotoViewer photo={open} today={data.today} weight={weights[open.date]} units={units}
          replace={upload.open} remove={() => remove(open.date)} close={() => setOpen(null)} />
      )}
      {upload.field}
    </div>
  );
}
