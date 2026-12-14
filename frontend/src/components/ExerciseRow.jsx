import { useEffect, useRef, useState } from 'react';
import {
  ArrowDownRight, ArrowUpRight, ChartLine, Check, Dumbbell, Info, Pencil, Repeat, Trophy,
} from 'lucide-react';
import { usePlan } from '../context/PlanContext.jsx';
import FavoriteButton from './FavoriteButton.jsx';
import ExerciseModal from './ExerciseModal.jsx';
import MarkForm from './MarkForm.jsx';
import AlternativeModal from './AlternativeModal.jsx';
import StatsModal from './StatsModal.jsx';
import { exerciseTarget, markSummary, resultText } from '../utils/planSummary.js';
import { isNewBest, trend } from '../utils/exerciseStats.js';

const THUMB = 160; // Zeichenfläche des Standbilds (2x, damit es auf Retina-Displays scharf bleibt)

// KI-Log Nr. 27
const PREVIEW = 'frame';

function Thumb({ url, label, onOpen }) {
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
      aria-label={`Show details for ${label}`}>
      {PREVIEW === 'frame' && <canvas ref={canvas} width={THUMB} height={THUMB} hidden={view !== 'frame'} />}
      {view === 'gif' && <img src={url} alt="" decoding="async" onError={() => setView('icon')} />}
      {view === 'icon' && <Dumbbell size={26} aria-hidden="true" className="icon-dumbbell" />}
    </button>
  );
}

function LastTime({ exercise }) {
  const { previous, result, loadType } = exercise;
  if (!previous) return <p className="ex-last">First time</p>;
  const direction = trend(result, previous, loadType);
  return (
    <p className="ex-last">
      Last time: <strong>{resultText(previous, loadType)}</strong>
      {direction === 'up' && <ArrowUpRight size={16} className="ex-trend is-up" aria-label="improved" />}
      {direction === 'down' && <ArrowDownRight size={16} className="ex-trend is-down" aria-label="less than last time" />}
    </p>
  );
}

// Schlanke Übungskarte: Bild, Name, Sätze, „Letztes Mal“. Statistik im Fenster hinter dem Diagramm-Knopf.
// current = Übung, die gerade dran ist (grün umrandet, Eingabe offen).
export default function ExerciseRow({ exercise, sessionId, available, current = false, today }) {
  const { refresh } = usePlan();
  const [open, setOpen] = useState(false);
  const [alternatives, setAlternatives] = useState(false);
  const [stats, setStats] = useState(false);
  const [editing, setEditing] = useState(false);
  // key: Formular baut sich nach neuem Laden mit den gespeicherten Werten neu auf
  const version = JSON.stringify([exercise.exerciseId, exercise.result, exercise.mark]);
  const { name, scheme, load } = exerciseTarget(exercise);
  const state = markSummary(exercise.mark);
  const done = Boolean(exercise.mark);
  const expanded = available && (current || editing);
  const newBest = isNewBest(exercise);

  // Nach dem Speichern klappt die Karte wieder zu
  useEffect(() => { setEditing(false); }, [version]);

  return (
    <li className={`exercise-row ex-card${current ? ' is-current' : ''}${done ? ' is-done' : ''}`}>
      <div className="ex-head">
        <Thumb url={exercise.imageUrl} label={name} onOpen={() => setOpen(true)} />
        <div className="ex-text">
          <h3 className="exercise-name">{name}</h3>
          <p className="ex-meta">{scheme}{load ? ` · ${load}` : ''}</p>
          <LastTime exercise={exercise} />
          {exercise.result
            ? (
              <p className="ex-today">
                <Check size={15} strokeWidth={3} aria-hidden="true" />
                Today: {resultText(exercise.result, exercise.loadType)}
                {newBest && <span className="ex-badge"><Trophy size={12} aria-hidden="true" />New best</span>}
              </p>
            )
            : done && <p className={`mark-state mark-state--${state.key}`}>{state.text}</p>}
        </div>
        <div className="ex-tools">
          {exercise.name && (
            <FavoriteButton exerciseId={exercise.exerciseId} favorite={exercise.favorite} label={name}
              className="favorite-star--inline" onChanged={() => refresh(true)} />
          )}
          <button type="button" className="ex-stats-button" onClick={() => setStats(true)}
            aria-label={`Show statistics for ${name}`}>
            <ChartLine size={18} aria-hidden="true" />
          </button>
        </div>
      </div>

      {expanded && (
        <div className="ex-body">
          <div className="exercise-actions">
            <button type="button" className="link-action" onClick={() => setOpen(true)}>
              <Info size={16} aria-hidden="true" />
              Exercise details
            </button>
            {exercise.swappable && (
              <button type="button" className="link-action" onClick={() => setAlternatives(true)}>
                <Repeat size={16} aria-hidden="true" />
                Alternative
              </button>
            )}
          </div>
          <MarkForm key={version} sessionId={sessionId} exercise={exercise} available={available} />
        </div>
      )}
      {available && !expanded && (
        <button type="button" className="link-action ex-expand" onClick={() => setEditing(true)}>
          <Pencil size={15} aria-hidden="true" />
          {done ? 'Edit result' : 'Enter result'}
        </button>
      )}

      {open && <ExerciseModal exercise={exercise} close={() => setOpen(false)} />}
      {alternatives && <AlternativeModal exercise={exercise} close={() => setAlternatives(false)} />}
      {stats && <StatsModal exercise={exercise} today={today} close={() => setStats(false)} />}
    </li>
  );
}
