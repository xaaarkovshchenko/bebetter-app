import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Camera, Download, Trash2, X } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { deletePhoto, loadPhoto, loadPhotos, loadWeights } from '../api/body.js';
import { loadAccount } from '../api/account.js';
import { formatWeight } from '../utils/units.js';
import { saveImage } from '../utils/photo.js';
import { shortDay, usePhotoUpload } from '../components/BodyCards.jsx';
import Hint from '../components/Hint.jsx';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { formatDate } from '../utils/locale.js';

const longDay = iso => formatDate(iso, { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' });

// Großansicht eines Fotos mit Löschen (und Ersetzen, wenn es das Foto von heute ist)
function PhotoViewer({ photo, today, weight, units, replace, remove, close }) {
  const { authorized } = useAuth();
  const { t } = useTranslation('profile');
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
        <button type="button" className="icon-button" onClick={close} aria-label={t('common:close')}><X size={20} aria-hidden="true" /></button>
      </div>
      <div className="photo-large">
        <img src={full || photo.thumbnail} alt={t('photos.alt', { date: longDay(photo.date) })} />
      </div>
      {error && <p role="alert" className="photo-error">{tMessage(error)}</p>}
      <div className="modal-foot">
        {!confirm ? (
          <>
            <button type="button" className="btn-danger" onClick={() => setConfirm(true)}>
              <Trash2 size={16} aria-hidden="true" />{t('common:delete')}</button>
            <button type="button" className="btn-secondary photo-download" disabled={!full}
              onClick={() => saveImage(full, `bebetter-progress-${photo.date}.jpg`)}>
              <Download size={16} aria-hidden="true" />{full ? t('common:download') : t('common:loading')}</button>
            {photo.date === today && (
              <button type="button" className="btn-primary" onClick={replace}><Camera size={16} aria-hidden="true" />{t('photos.replace')}</button>
            )}
          </>
        ) : (
          <>
            <span className="catalog-today-note">{t('photos.deleteConfirm')}</span>
            <button type="button" className="btn-secondary" onClick={() => setConfirm(false)}>{t('common:cancel')}</button>
            <button type="button" className="btn-danger" onClick={remove}>{t('common:delete')}</button>
          </>
        )}
      </div>
    </dialog>
  );
}

export default function PhotoAlbumPage() {
  const { user, authorized } = useAuth();
  const { t } = useTranslation('profile');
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
        <Link className="back-link" to="/profile"><ArrowLeft size={18} aria-hidden="true" />{t('common:nav.profile')}</Link>
        <div className="album-title">
          <h1 className="dash-title">{t('photos.title')}</h1>
          <button type="button" className="btn-primary" disabled={upload.busy || !data} onClick={upload.open}>
            <Camera size={18} aria-hidden="true" />{upload.busy ? t('common:saving') : hasToday ? t('photos.replaceToday') : t('photos.today')}
          </button>
        </div>
        <p className="dash-muted">{t('photos.albumIntro')}</p>
      </header>
      {upload.error && <p role="alert" className="dash-status">{tMessage(upload.error)}</p>}
      {error && <p role="alert" className="dash-status">{tMessage(error)}</p>}
      {!data && !error && <p className="dash-status">{t('common:loading')}</p>}
      {data && data.photos.length === 0 && (
        <div className="profile-empty album-empty"><strong>{t('photos.emptyTitle')}</strong>
          <p>{t('photos.albumEmpty')}</p></div>
      )}
      {data && data.photos.length > 0 && (
        <ul className="album-grid">
          {data.photos.map(p => (
            <li key={p.date}>
              <button type="button" className="photo-tile" onClick={() => setOpen(p)}
                aria-label={t('photos.openPhoto', { date: longDay(p.date) })}>
                <img src={p.thumbnail} alt="" />
                <span className="photo-date">{shortDay(p.date)}{weights[p.date] != null
                  ? ` · ${formatWeight(weights[p.date], units)}` : ''}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {data && data.photos.length > 0 && (
        <Hint className="chart-note album-note">{t('photos.albumNote')}</Hint>
      )}
      {open && (
        <PhotoViewer photo={open} today={data.today} weight={weights[open.date]} units={units}
          replace={upload.open} remove={() => remove(open.date)} close={() => setOpen(null)} />
      )}
      {upload.field}
    </div>
  );
}
