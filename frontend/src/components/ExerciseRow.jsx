import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ArrowDownRight, ArrowUpRight, Check, ChevronRight, Dumbbell, Repeat, Trash2, Trophy,
} from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { usePlan } from '../context/PlanContext.jsx';
import FavoriteButton from './FavoriteButton.jsx';
import AlternativeModal from './AlternativeModal.jsx';
import { useAuth } from '../context/AuthContext.jsx';
import { removeExercise } from '../api/plan.js';
import { exerciseTarget, markSummary, resultText } from '../utils/planSummary.js';
import { isNewBest, trend } from '../utils/exerciseStats.js';

const THUMB = 240; // Zeichenfläche des Standbilds (2x, damit es auf Retina-Displays scharf bleibt)

// KI-Log Nr. 27
const PREVIEW = 'frame';

function Thumb({ url, label, onOpen }) {
  const { t } = useTranslation('training');
  const button = useRef(null);
  const canvas = useRef(null);
  const [near, setNear] = useState(false); // Vorschau liegt (fast) im sichtbaren Bereich
  const [view, setView] = useState('icon'); // 'icon' | 'frame' | 'gif'

  // Bilder erst laden, wenn die Zeile in die Nähe des sichtbaren Bereichs kommt
  useEffect(() => {
    setNear(false);
    if (PREVIEW === 'icon' || !url) return undefined;
    const el = button.current;
    if (!el || typeof IntersectionObserver === 'undefined') {
      setNear(true);
      return undefined;
    }
    const observer = new IntersectionObserver(entries => {
      if (entries.some(e => e.isIntersecting)) {
        setNear(true);
        observer.disconnect();
      }
    }, { rootMargin: '300px' });
    observer.observe(el);
    return () => observer.disconnect();
  }, [url]);

  useEffect(() => {
    setView('icon');
    if (PREVIEW === 'icon' || !url || !near) return undefined;
    if (PREVIEW === 'gif') {
      setView('gif');
      return undefined;
    }
    let active = true;
    const img = new Image();
    img.onload = () => {
      if (!active) return;
      if (!img.naturalWidth || !canvas.current) { setView('gif'); return; }
      try {
        const ctx = canvas.current.getContext('2d');
        const scale = Math.min(THUMB / img.naturalWidth, THUMB / img.naturalHeight);
        const w = img.naturalWidth * scale;
        const h = img.naturalHeight * scale;
        ctx.fillStyle = '#fff';
        ctx.fillRect(0, 0, THUMB, THUMB);
        ctx.drawImage(img, (THUMB - w) / 2, (THUMB - h) / 2, w, h);
        setView('frame');
      } catch {
        setView('gif'); // Zeichnen nicht möglich: Bild direkt anzeigen
      }
    };
    img.onerror = () => { if (active) setView('icon'); };
    img.src = url;
    return () => { active = false; img.onload = null; img.onerror = null; };
  }, [url, near]);

  return (
    <button ref={button} type="button" tabIndex={-1} onClick={onOpen}
      className={`exercise-thumb${view === 'icon' ? ' exercise-thumb--empty' : ''}`}
      aria-label={t('row.showDetails', { name: label })}>
      {PREVIEW === 'frame' && <canvas ref={canvas} width={THUMB} height={THUMB} hidden={view !== 'frame'} />}
      {view === 'gif' && <img src={url} alt="" decoding="async" onError={() => setView('icon')} />}
      {view === 'icon' && <Dumbbell size={26} aria-hidden="true" className="icon-dumbbell" />}
    </button>
  );
}

function LastTime({ exercise }) {
  const { t } = useTranslation('training');
  const { previous, result, loadType } = exercise;
  if (!previous) return <p className="ex-last">{t('row.firstTime')}</p>;
  const direction = trend(result, previous, loadType);
  return (
    <p className="ex-last">
      {t('row.lastTime')}: <strong>{resultText(previous, loadType)}</strong>
      {direction === 'up' && <ArrowUpRight size={16} className="ex-trend is-up" aria-label={t('row.improved')} />}
      {direction === 'down' && <ArrowDownRight size={16} className="ex-trend is-down" aria-label={t('row.less')} />}
    </p>
  );
}

// Kompakte Übungskarte: Nummer, Bild mit Stern (oben links), Name, Ziel, „Letztes Mal“/„Heute“,
// Alternativen (rechts). Die ganze Karte öffnet die Übungsseite (Details, Eintragen, Verlauf).
// current = Übung, die gerade dran ist (grün umrandet, blinkendes „Next up“ oben rechts).
export default function ExerciseRow({ exercise, sessionId, number, current = false }) {
  const { refresh } = usePlan();
  const { authorized } = useAuth();
  const { t } = useTranslation('training');
  const navigate = useNavigate();
  const [alternatives, setAlternatives] = useState(false);
  const { name, scheme, load } = exerciseTarget(exercise);
  const state = markSummary(exercise.mark);
  const done = Boolean(exercise.mark);
  const newBest = isNewBest(exercise);
  const to = `/session/${sessionId}/exercise/${exercise.planExerciseId}`;
  // Selbst hinzugefügte Übung lässt sich entfernen, solange nichts eingetragen ist
  const removable = exercise.extra && !exercise.result && !exercise.mark;

  async function remove() {
    try {
      await removeExercise(authorized, exercise.planExerciseId);
      await refresh(true);
    } catch { /* Anzeige bleibt wie sie ist */ }
  }

  return (
    <li className={`exercise-row ex-card${current ? ' is-current' : ''}${done ? ' is-done' : ''}`}>
      {current && <span className="ex-next">{t('row.nextUp')}</span>}
      <div className="ex-head">
        {number != null && <span className="ex-index" aria-hidden="true">{number}</span>}
        <div className="ex-media">
          <Thumb url={exercise.imageUrl} label={name} onOpen={() => navigate(to)} />
          {exercise.name && (
            <FavoriteButton exerciseId={exercise.exerciseId} favorite={exercise.favorite} label={name}
              className="favorite-star--corner" onChanged={() => refresh(true)} />
          )}
        </div>
        <div className="ex-text">
          <h3 className="exercise-name">
            <Link to={to} className="ex-link">{name}</Link>
          </h3>
          <p className="ex-meta">{scheme}{load ? ` · ${load}` : ''}{exercise.extra ? ` · ${t('row.added')}` : ''}</p>
          {exercise.result
            ? (
              <p className="ex-today">
                <Check size={15} strokeWidth={3} aria-hidden="true" />
                {t('row.today')}: {resultText(exercise.result, exercise.loadType)}
                {newBest && <span className="ex-badge"><Trophy size={12} aria-hidden="true" />{t('row.newBest')}</span>}
              </p>
            )
            : done ? <p className={`mark-state mark-state--${state.key}`}>{state.text}</p>
              : <LastTime exercise={exercise} />}
          {(exercise.swappable || removable) && (
            <p className="ex-pills">
              {removable && (
                <button type="button" className="ex-pill ex-pill--remove" onClick={remove}
                  aria-label={t('row.removeLabel', { name })} title={t('row.remove')}>
                  <Trash2 size={14} aria-hidden="true" />
                  <span className="ex-pill-label">{t('row.remove')}</span>
                </button>
              )}
              {exercise.swappable && (
                <button type="button" className="ex-pill" onClick={() => setAlternatives(true)}>
                  <Repeat size={14} aria-hidden="true" />
                  {t('row.alternatives')}
                </button>
              )}
            </p>
          )}
        </div>
        <ChevronRight size={22} aria-hidden="true" className="ex-chevron" />
      </div>

      {alternatives && <AlternativeModal exercise={exercise} close={() => setAlternatives(false)} />}
    </li>
  );
}
