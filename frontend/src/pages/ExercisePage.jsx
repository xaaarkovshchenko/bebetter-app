import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  ArrowLeft, Check, ChevronLeft, ChevronRight, Clock, Dumbbell, Info, Lock, Repeat, Target, Trophy, User,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { usePlan } from '../context/PlanContext.jsx';
import { loadAlternatives, swapExercise } from '../api/plan.js';
import FavoriteButton from '../components/FavoriteButton.jsx';
import MarkForm from '../components/MarkForm.jsx';
import ExerciseProgress from '../components/ExerciseProgress.jsx';
import { Instructions } from '../components/ExerciseModal.jsx';
import ApiDownBanner from '../components/ApiDownBanner.jsx';
import {
  availability, exerciseTarget, loadText, muscleGroupName, resultText,
} from '../utils/planSummary.js';
import { isNewBest, nextOpenExercise } from '../utils/exerciseStats.js';

const capitalize = text => (text ? text[0].toUpperCase() + text.slice(1) : text);

// Kachel oben auf der Übungsseite; fehlender Wert = „–“ mit Hinweis darunter
function Tile({ icon: Icon, label, value, note }) {
  return (
    <li className="ex-tile">
      <span><Icon size={14} aria-hidden="true" />{label}</span>
      <strong className={value ? undefined : 'is-missing'}>{value || '–'}</strong>
      {note && <small>{note}</small>}
    </li>
  );
}

// Großes, bewegtes Übungsbild (GIF aus ExerciseDB)
function Animation({ exercise }) {
  const [broken, setBroken] = useState(false);
  useEffect(() => setBroken(false), [exercise.imageUrl]);
  if (!exercise.imageUrl || broken) {
    return (
      <div className="ex-animation is-empty">
        <Dumbbell size={40} aria-hidden="true" className="icon-dumbbell" />
        <p>No animation available.</p>
      </div>
    );
  }
  return (
    <div className="ex-animation">
      <img src={exercise.imageUrl} alt={`${exercise.name}: how it is done`} onError={() => setBroken(true)} />
    </div>
  );
}

// Alternativen derselben Muskelgruppe direkt auf der Seite (nur solange kein Ergebnis gespeichert ist)
function Alternatives({ exercise }) {
  const { authorized } = useAuth();
  const { refresh } = usePlan();
  const [list, setList] = useState(null);
  const [message, setMessage] = useState('');
  const [pending, setPending] = useState(false);

  useEffect(() => {
    let active = true;
    setList(null);
    setMessage('');
    loadAlternatives(authorized, exercise.planExerciseId)
      .then(data => { if (active) setList(data); })
      .catch(e => { if (active) setMessage(e.message); });
    return () => { active = false; };
  }, [authorized, exercise.planExerciseId, exercise.exerciseId]);

  async function choose(id) {
    setPending(true);
    setMessage('');
    try {
      await swapExercise(authorized, exercise.planExerciseId, id);
      await refresh(true);
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } catch (e) {
      setMessage(e.message);
    } finally {
      setPending(false);
    }
  }

  return (
    <section className="ex-section" aria-labelledby="alt-title">
      <h2 id="alt-title" className="ex-section-title">Alternatives · {muscleGroupName(exercise.bodyPart)}</h2>
      {list === null && !message && <p role="status" className="dash-empty">Loading alternatives...</p>}
      {message && <p role="alert" className="mark-message">{message}</p>}
      {list && list.length === 0 && <p className="ex-empty">No other exercise fits your equipment and level.</p>}
      {list && list.length > 0 && (
        <ul className="ex-alternatives">
          {list.map(a => (
            <li key={a.exerciseId}>
              {a.imageUrl
                ? <img className="ex-alt-image" src={a.imageUrl} alt="" loading="lazy" />
                : <span className="ex-alt-image is-empty" aria-hidden="true"><Dumbbell size={24} /></span>}
              <strong>{a.name}</strong>
              <small>
                {a.repTarget} reps{loadText(a.weight, a.loadType) ? ` · ${loadText(a.weight, a.loadType)}` : ''}
                {a.best && ` · Best ${resultText(a.best, a.loadType)}`}
              </small>
              {a.favorite && <small className="ex-alt-favorite">Favorite</small>}
              <button type="button" className="ex-alt-use" disabled={pending} onClick={() => choose(a.exerciseId)}>
                <Repeat size={15} aria-hidden="true" /> Use instead
              </button>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

// Übungsseite einer Einheit: Bild, Kacheln, Eintragen mit „Save & next“, Alternativen, Verlauf, Anleitung
export default function ExercisePage() {
  const { id, exerciseId } = useParams();
  const navigate = useNavigate();
  const { plan, busy, error, refresh } = usePlan();
  const reload = () => refresh().catch(() => {});

  useEffect(() => { if (!plan) refresh().catch(() => {}); }, [plan, refresh]);
  useEffect(() => { window.scrollTo(0, 0); }, [exerciseId]);

  const session = plan?.sessions?.find(s => String(s.sessionId) === id);
  const list = session?.exercises ?? [];
  const index = list.findIndex(e => String(e.planExerciseId) === exerciseId);
  const exercise = index >= 0 ? list[index] : null;
  const back = `/session/${id}`;
  const link = e => `/session/${id}/exercise/${e.planExerciseId}`;
  const prev = index > 0 ? list[index - 1] : null;
  const next = index >= 0 && index < list.length - 1 ? list[index + 1] : null;
  const following = exercise ? nextOpenExercise(session, exercise.planExerciseId) : null;
  const access = session ? availability(session, plan.today) : null;

  if (!exercise) {
    return (
      <div className="session-detail">
        <Link className="back-link" to={back}><ArrowLeft size={18} aria-hidden="true" />Back to session</Link>
        {busy
          ? <p role="status" className="detail-status">Loading exercise...</p>
          : <p className="detail-empty">Exercise not found in this session. After a week change,
              please go back to the training overview.</p>}
      </div>
    );
  }

  const { name, scheme, load } = exerciseTarget(exercise);
  const best = exercise.best ? resultText(exercise.best, exercise.loadType) : '';
  const last = exercise.previous ? resultText(exercise.previous, exercise.loadType) : '';
  const afterSave = () => navigate(following ? link(following) : back);
  // Nur bei der ersten Eingabe weiterspringen; beim Korrigieren auf der Seite bleiben
  const saveLabel = exercise.result ? 'Update result' : following ? 'Save & next exercise' : 'Save & finish';

  return (
    <div className="session-detail exercise-page">
      <nav className="ex-nav" aria-label="Exercises of this session">
        <Link className="back-link" to={back}>
          <ArrowLeft size={18} aria-hidden="true" />
          Session {session.label}
        </Link>
        <span className="ex-count">Exercise {index + 1} of {list.length}</span>
        <ol className="ex-dots">
          {list.map((e, i) => (
            <li key={e.planExerciseId}>
              <Link to={link(e)} aria-label={`Exercise ${i + 1}: ${e.name || 'exercise'}${e.mark ? ' (recorded)' : ''}`}
                aria-current={i === index ? 'step' : undefined}
                className={`${e.mark ? 'is-done' : ''}${i === index ? ' is-current' : ''}`} />
            </li>
          ))}
        </ol>
      </nav>

      <div className="detail-banner">
        <ApiDownBanner missing={plan && !plan.exerciseDataAvailable} error={error} busy={busy} retry={reload} />
      </div>

      <div className="ex-layout">
        <div className="ex-main">
          <header className="ex-title-row">
            <div>
              <h1 className="detail-title">{name}</h1>
              <p className="ex-subtitle">
                {[muscleGroupName(exercise.bodyPart), capitalize(exercise.equipment), scheme].filter(Boolean).join(' · ')}
              </p>
            </div>
            {exercise.name && (
              <FavoriteButton exerciseId={exercise.exerciseId} favorite={exercise.favorite} label={name}
                className="favorite-star--inline" onChanged={() => refresh(true)} />
            )}
          </header>

          <ul className="ex-tiles">
            <Tile icon={Target} label="Target" value={scheme.replace(' reps', '')} note={load} />
            <Tile icon={Clock} label="Last time" value={last} note={last ? '' : 'first time'} />
            <Tile icon={Trophy} label="Personal best" value={best}
              note={best ? (isNewBest(exercise) ? 'new today' : '') : 'no result yet'} />
            <Tile icon={User} label="Muscle group" value={muscleGroupName(exercise.bodyPart)} />
            <Tile icon={Dumbbell} label="Equipment" value={capitalize(exercise.equipment)} note={exercise.equipment ? '' : 'not available'} />
          </ul>

          <div className="ex-media-row">
            <Animation exercise={exercise} />
            <div className="ex-side">
              <details className="ex-howto">
                <summary><Info size={16} aria-hidden="true" /> How to do it</summary>
                {exercise.instructions?.length
                  ? <Instructions steps={exercise.instructions} />
                  : <p className="ex-empty">No instructions available for this exercise.</p>}
              </details>
              <section className="ex-section" aria-labelledby="progress-title">
                <h2 id="progress-title" className="ex-section-title">Progress</h2>
                <ExerciseProgress exercise={exercise} today={plan.today} />
              </section>
            </div>
          </div>
        </div>

        <aside className="ex-entry" aria-labelledby="entry-title">
          <h2 id="entry-title" className="ex-section-title">Your result today</h2>
          {exercise.result && (
            <p className="ex-today">
              <Check size={15} strokeWidth={3} aria-hidden="true" />
              Saved: {resultText(exercise.result, exercise.loadType)}
            </p>
          )}
          {session.available
            ? <MarkForm key={JSON.stringify([exercise.exerciseId, exercise.result, exercise.mark])}
                sessionId={session.sessionId} exercise={exercise} available
                saveLabel={saveLabel} onSaved={exercise.result ? undefined : afterSave} />
            : <p className="session-availability is-locked"><Lock size={14} aria-hidden="true" />{access.text}</p>}
          <p className="chart-note">The app works out your next weight from the repetitions.</p>
          <div className="ex-step-nav">
            {prev
              ? <Link className="muscle-chip" to={link(prev)}><ChevronLeft size={16} aria-hidden="true" />Previous</Link>
              : <span />}
            {next
              ? <Link className="muscle-chip" to={link(next)}>Next<ChevronRight size={16} aria-hidden="true" /></Link>
              : <Link className="muscle-chip" to={back}>Overview<ChevronRight size={16} aria-hidden="true" /></Link>}
          </div>
        </aside>

        {exercise.swappable && (
          <div className="ex-more">
            <Alternatives exercise={exercise} />
          </div>
        )}
      </div>
    </div>
  );
}
