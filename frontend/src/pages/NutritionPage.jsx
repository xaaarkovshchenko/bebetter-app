import { useCallback, useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { Link } from 'react-router-dom';
import { MessageCircle, Plus, Sparkles } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import NutritionAssistant from '../components/NutritionAssistant.jsx';
import PhotoCapture from '../components/PhotoCapture.jsx';
import DayCard, { DayNav } from '../components/nutrition/DayCard.jsx';
import AddSheet from '../components/nutrition/AddSheet.jsx';
import EntryList from '../components/nutrition/EntryList.jsx';
import TipCard from '../components/nutrition/TipCard.jsx';
import MealIdeas from '../components/nutrition/MealIdeas.jsx';
import WeekView from '../components/nutrition/WeekView.jsx';
import Sheet from '../components/nutrition/Sheet.jsx';
import ManualSheet from '../components/nutrition/ManualSheet.jsx';
import RecentSheet from '../components/nutrition/RecentSheet.jsx';
import {
  giveAiConsent, loadNutritionHistory, loadNutritionStatus, loadToday, savePreferences,
} from '../api/nutrition.js';
import { toAnswers } from '../utils/nutrition.js';
import '../nutrition.css';

// Ernährung: zuerst fragt der Assistent, danach Tagesziel, Plan und Tagebuch
export default function NutritionPage() {
  const { t } = useTranslation('nutrition');
  const { authorized } = useAuth();
  const [status, setStatus] = useState(null);
  const [today, setToday] = useState(null);
  const [error, setError] = useState('');
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [assistantError, setAssistantError] = useState('');

  const refresh = useCallback(async () => {
    try {
      const s = await loadNutritionStatus(authorized);
      setStatus(s);
      if (s.consentGiven && s.preferences) setToday(await loadToday(authorized));
      setError('');
    } catch (e) {
      setError(e.message);
    }
  }, [authorized]);

  useEffect(() => { refresh(); }, [refresh]);

  async function consent() {
    setBusy(true);
    try {
      const s = await giveAiConsent(authorized);
      setStatus(s);
      // Neue Fassung des Hinweises bei bestehenden Antworten: direkt zum Tag
      if (s.preferences) setToday(await loadToday(authorized));
      setAssistantError('');
      return true;
    } catch (e) {
      setAssistantError(tMessage(e.message));
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function finish(answers) {
    setBusy(true);
    try {
      await savePreferences(authorized, answers);
      setEditing(false);
      setAssistantError('');
      await refresh();
    } catch (e) {
      setAssistantError(tMessage(e.fields?.dislikes ?? e.fields?.mealsPerDay ?? e.message));
    } finally {
      setBusy(false);
    }
  }

  if (error) {
    return (
      <div className="nutrition">
        <Header usage={null} />
        <p role="alert" className="form-errors">{tMessage(error)}
          {error.includes('profile') && <> <Link to="/profile">{t('page.openProfile')}</Link></>}</p>
      </div>
    );
  }
  if (!status) return <div className="nutrition"><Header usage={null} /><p role="status">{t('common:loading')}</p></div>;

  const needsAssistant = !status.consentGiven || !status.preferences || editing;
  return (
    <div className="nutrition">
      <Header usage={!needsAssistant ? today?.usage : null} />
      {needsAssistant && (
        <NutritionAssistant needsConsent={!status.consentGiven} initial={status.preferences ? toAnswers(status.preferences) : null}
          onConsent={consent} onFinish={finish} busy={busy} error={assistantError}
          onCancel={status.preferences ? () => setEditing(false) : () => window.history.back()} />
      )}
      {!needsAssistant && !today && <p role="status">{t('page.loadingDay')}</p>}
      {!needsAssistant && today && (
        <Day today={today} refresh={refresh} authorized={authorized} />
      )}
      {!needsAssistant && today && (
        <button type="button" className="assistant-fab" onClick={() => setEditing(true)}>
          <span><MessageCircle size={18} aria-hidden="true" /></span>{t('assistant.fab')}
        </button>
      )}
    </div>
  );
}

function Header({ usage }) {
  const { t } = useTranslation('nutrition');
  const [open, setOpen] = useState(false);
  return (
    <header className="nutrition-header">
      <div className="nutrition-title-row">
        <h1 className="training-title">{t('page.title')}</h1>
        {usage && (
          <button type="button" className="quota-button" aria-expanded={open} aria-label={t('page.quotaAria', { photos: usage.photosLeft, ideas: usage.plansLeft })}
            onClick={() => setOpen(o => !o)}>
            <Sparkles size={18} aria-hidden="true" /><em>{usage.photosLeft}</em>
          </button>
        )}
      </div>
      {usage && open && <p className="ai-quota" role="status">{t('page.quota', { photos: usage.photosLeft, ideas: usage.plansLeft })}</p>}
    </header>
  );
}

// Heute | Ideen | Woche. Heute: Tag wechseln, Tageskarte, Foto-Knopf mit Plus, Hinweis, Liste. Frühere Tage nur ansehen.
function Day({ today, refresh, authorized }) {
  const { t } = useTranslation('nutrition');
  const [tab, setTab] = useState('today');
  const [history, setHistory] = useState(null);
  const [selected, setSelected] = useState(null);
  const [viewed, setViewed] = useState(null);
  const [viewError, setViewError] = useState('');
  const [sheet, setSheet] = useState(null);
  const photo = useRef(null);

  // Verlauf der letzten 7 Tage: Tageswechsel und Woche
  const signature = `${today.eaten.kcal}-${today.eaten.proteinG}-${today.entries.length}`;
  useEffect(() => {
    let live = true;
    loadNutritionHistory(authorized, 7).then(h => { if (live) setHistory(h); }).catch(() => { if (live) setHistory([]); });
    return () => { live = false; };
  }, [authorized, signature]);

  // Früherer Tag: nur ansehen
  const loadDay = useCallback(date => loadToday(authorized, date).then(setViewed), [authorized]);
  useEffect(() => {
    if (!selected) { setViewed(null); setViewError(''); return undefined; }
    let live = true;
    setViewError('');
    loadToday(authorized, selected).then(v => { if (live) setViewed(v); })
      .catch(e => { if (live) { setViewed(null); setViewError(tMessage(e.message)); } });
    return () => { live = false; };
  }, [authorized, selected]);

  const readOnly = Boolean(selected);
  const shown = readOnly ? viewed : today;
  const goal = today.targets.daily;
  const noneLeft = today.usage.photosLeft === 0;

  function afterSaved(done) {
    if (done) setSheet(null);
    return refresh();
  }

  // Kamera oder Galerie: erst die Eingabe öffnen (braucht die Berührung), dann das Fenster schließen
  const pickWith = open => { open(); setSheet(null); };

  const tabs = [['today', t('tabs.today')], ['ideas', t('tabs.ideas')], ['week', t('tabs.week')]];
  return (
    <>
      <div className="seg-tabs" role="tablist" aria-label={t('tabs.aria')}>
        {tabs.map(([key, label]) => (
          <button key={key} type="button" role="tab" aria-selected={tab === key}
            className={tab === key ? 'is-active' : ''} onClick={() => setTab(key)}>{label}</button>
        ))}
      </div>

      {tab === 'week' && <WeekView history={history} goal={goal} />}
      {tab === 'ideas' && <MealIdeas today={today} refresh={refresh} authorized={authorized} />}

      {tab === 'today' && (
        <>
          <DayNav dates={history?.map(d => d.date)} selected={selected} onSelect={setSelected} />
          {viewError && <p role="alert" className="form-errors">{viewError}</p>}
          {readOnly && !shown && !viewError && <p role="status">{t('page.loadingDay')}</p>}
          {shown && (
            <div className="day-grid">
              <div className="day-left">
                <DayCard today={shown} onWater={readOnly ? null : () => setSheet('add')} />
                {!readOnly && (
                  <div className="go-row">
                    <PhotoCapture ref={photo} authorized={authorized} today={today} onSaved={afterSaved} />
                    <button type="button" className="card more-button" aria-label={t('add.aria')} onClick={() => setSheet('add')}>
                      <Plus size={24} aria-hidden="true" /></button>
                  </div>
                )}
                {readOnly ? <p className="nutrition-note">{t('page.readOnly')}</p>
                  : <TipCard today={today} onIdeas={() => setTab('ideas')} />}
              </div>
              <div className="day-right">
                <EntryList today={shown} authorized={authorized} readOnly={readOnly}
                  refresh={readOnly ? () => loadDay(selected) : refresh} />
              </div>
            </div>
          )}
        </>
      )}

      {sheet === 'add' && (
        <AddSheet authorized={authorized} water={today.water} noneLeft={noneLeft} onClose={() => setSheet(null)}
          onCamera={() => pickWith(() => photo.current?.openCamera())} onGallery={() => pickWith(() => photo.current?.openLibrary())}
          onText={() => setSheet('text')} onRecent={() => setSheet('recent')} />
      )}
      {sheet === 'text' && <ManualSheet authorized={authorized} onClose={() => setSheet(null)} onSaved={() => afterSaved(true)} />}
      {sheet === 'recent' && <RecentSheet authorized={authorized} onClose={() => setSheet(null)} onSaved={() => afterSaved(true)} />}

      <p className="nutrition-note">{t('page.disclaimerShort')}{' '}
        <button type="button" className="link-like" onClick={() => setSheet('note')}>{t('page.aiNoteLink')}</button></p>
      {sheet === 'note' && (
        <Sheet title={t('page.aiNoteTitle')} onClose={() => setSheet(null)}>
          <p>{t('page.disclaimer')}</p>
          <p>{t('photo.privacy')}</p>
        </Sheet>
      )}
    </>
  );
}
