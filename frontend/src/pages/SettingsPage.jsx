import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, Bot, Download, FastForward, RotateCcw, KeyRound, Languages, LifeBuoy, Send, ShieldCheck, Sparkles, Trash2, UserRound } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { changeLanguage, tMessage } from '../i18n/index.js';
import { LANGUAGES, formatDate } from '../utils/locale.js';
import { useAuth } from '../context/AuthContext.jsx';
import { openAdmin } from '../api/adminSso.js';
import { loadSimulation, resetSimulation, simulateNextDay, simulateNextWeek } from '../api/plan.js';
import { usePlan } from '../context/PlanContext.jsx';
import {
  changePassword, checkPassword, createAdminToken, createTelegramLink, deleteAccount, disconnectTelegram, exportAccount, loadAccount,
  loadTelegram, sendSupport, setTelegramReminder, updateAccount, updateSettings,
} from '../api/account.js';
import {
  deleteNutritionData, exportNutrition, giveAiConsent, loadNutritionStatus, withdrawAiConsent,
} from '../api/nutrition.js';
import FormErrors from '../components/FormErrors.jsx';
import Hint from '../components/Hint.jsx';
import { applyMotion, motionSetting } from '../utils/motion.js';

const longDate = iso => formatDate(iso, { day: 'numeric', month: 'short', year: 'numeric' });

function Section({ icon: Icon, title, className = '', children }) {
  return (
    <section className={`dash-card settings-card ${className}`}>
      <div className="card-title"><Icon size={20} aria-hidden="true" /><h2>{title}</h2></div>
      {children}
    </section>
  );
}

// Sprache der App: sofort umschalten und im Konto speichern (gilt dann auf jedem Gerät)
function Language({ account, setAccount }) {
  const { authorized } = useAuth();
  const { t, i18n } = useTranslation('settings');
  const [error, setError] = useState('');
  async function choose(language) {
    setError('');
    changeLanguage(language);
    try { setAccount(await updateSettings(authorized, { language })); } catch (e) { setError(e.message); }
  }
  return (
    <Section icon={Languages} title={t('language.title')} className="settings-full">
      <p className="dash-muted">{t('language.text')}</p>
      <div className="option-chips" role="group" aria-label={t('language.title')}>
        {LANGUAGES.map(l => (
          <button key={l.code} type="button" lang={l.code}
            className={`option-chip${i18n.language === l.code ? ' is-active' : ''}`}
            aria-pressed={i18n.language === l.code} onClick={() => choose(l.code)}>{l.name}</button>
        ))}
      </div>
      {!account.language && <Hint className="chart-note">{t('language.fromBrowser')}</Hint>}
      {error && <p role="alert">{tMessage(error)}</p>}
    </Section>
  );
}

// Animationen an/aus: gilt sofort und auf diesem Gerät (wie „Bewegung reduzieren“ am Gerät)
function Motion() {
  const { t } = useTranslation('settings');
  const [on, setOn] = useState(motionSetting);
  const systemReduced = typeof window.matchMedia === 'function'
    && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const choose = next => { applyMotion(next); setOn(next); };
  return (
    <Section icon={Sparkles} title={t('motion.title')} className="settings-full">
      <p className="dash-muted">{t('motion.text')}</p>
      <div className="option-chips" role="group" aria-label={t('motion.title')}>
        {[true, false].map(value => (
          <button key={String(value)} type="button" className={`option-chip${on === value ? ' is-active' : ''}`}
            aria-pressed={on === value} onClick={() => choose(value)}>
            {value ? t('motion.on') : t('motion.off')}
          </button>
        ))}
      </div>
      {systemReduced && on && <Hint className="chart-note">{t('motion.system')}</Hint>}
    </Section>
  );
}

function AiConsent() {
  const { authorized } = useAuth();
  const { t } = useTranslation('settings');
  const [status, setStatus] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    loadNutritionStatus(authorized).then(setStatus).catch(e => setError(e.message));
  }, []);
  async function run(call) {
    setBusy(true); setError('');
    try { setStatus(await call(authorized)); } catch (e) { setError(e.message); } finally { setBusy(false); }
  }
  return (
    <Section icon={Bot} title={t('ai.title')} className="settings-full">
      <p className="settings-note">{t('ai.text')}</p>
      {!status && !error && <p className="dash-empty">{t('common:loading')}</p>}
      {status && (status.consentGiven ? (
        <div className="settings-row">
          <span className="settings-ok">{t('ai.agreedOn', { date: longDate(status.consentAt) })}</span>
          <button type="button" className="btn-secondary" disabled={busy} onClick={() => run(withdrawAiConsent)}>
            {t('ai.withdraw')}</button>
        </div>
      ) : (
        <div className="settings-row">
          <span className="dash-muted">{t('ai.notAgreed')}</span>
          <button type="button" className="btn-primary" disabled={busy} onClick={() => run(giveAiConsent)}>
            {t('ai.agree')}</button>
        </div>
      ))}
      {status?.consentGiven && <Hint className="chart-note">{t('ai.afterWithdraw')}</Hint>}
      {error && <p role="alert">{tMessage(error)}</p>}
    </Section>
  );
}

const REMINDER_HOURS = [7, 12, 18, 20];
const hourLabel = h => `${String(h).padStart(2, '0')}:00`;

// Telegram-Bot verbinden: Einmal-Link öffnen, danach prüft die Seite alle 3 s, ob die Verbindung steht.
// Ohne eingerichteten Bot auf dem Server (enabled false) bleibt der Bereich unsichtbar.
function Telegram() {
  const { authorized } = useAuth();
  const { t } = useTranslation('settings');
  const [status, setStatus] = useState(null);
  const [link, setLink] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    loadTelegram(authorized).then(setStatus).catch(() => setStatus(null));
  }, []);
  useEffect(() => {
    if (!link || status?.connected) return undefined;
    const timer = setInterval(() => {
      loadTelegram(authorized).then(s => { setStatus(s); if (s.connected) setLink(null); }).catch(() => {});
    }, 3000);
    const stop = setTimeout(() => setLink(null), link.expiresInMinutes * 60000);
    return () => { clearInterval(timer); clearTimeout(stop); };
  }, [link, status?.connected]);
  async function run(call) {
    setBusy(true); setError('');
    try { await call(); } catch (e) { setError(e.message); } finally { setBusy(false); }
  }
  if (!status?.enabled) return null;
  const hours = status.reminderHour == null || REMINDER_HOURS.includes(status.reminderHour)
    ? REMINDER_HOURS : [...REMINDER_HOURS, status.reminderHour].sort((a, b) => a - b);
  return (
    <Section icon={Send} title={t('telegram.title')} className="settings-full">
      <p className="settings-note">{t('telegram.text')}</p>
      {status.connected ? (
        <>
          <div className="settings-row">
            <span className="settings-ok">{t('telegram.connectedSince', { date: longDate(status.connectedAt) })}</span>
            <button type="button" className="btn-secondary" disabled={busy}
              onClick={() => run(async () => { await disconnectTelegram(authorized); setStatus(await loadTelegram(authorized)); })}>
              {t('telegram.disconnect')}</button>
          </div>
          <p className="dash-muted">{t('telegram.reminder')}</p>
          <div className="option-chips" role="group" aria-label={t('telegram.reminder')}>
            {[null, ...hours].map(h => (
              <button key={h ?? 'off'} type="button" disabled={busy}
                className={`option-chip${status.reminderHour === h ? ' is-active' : ''}`}
                aria-pressed={status.reminderHour === h}
                onClick={() => run(async () => setStatus(await setTelegramReminder(authorized, h)))}>
                {h == null ? t('telegram.off') : hourLabel(h)}</button>
            ))}
          </div>
        </>
      ) : link ? (
        <div className="settings-row">
          <span className="dash-muted" role="status">{t('telegram.waiting', { minutes: link.expiresInMinutes })}</span>
          <button type="button" className="btn-primary"
            onClick={() => window.open(link.url, '_blank', 'noopener,noreferrer')}>{t('telegram.open')}</button>
        </div>
      ) : (
        <div className="settings-row">
          <span className="dash-muted">@{status.botUsername}</span>
          <button type="button" className="btn-primary" disabled={busy}
            onClick={() => run(async () => setLink(await createTelegramLink(authorized)))}>
            {t('telegram.connect')}</button>
        </div>
      )}
      <Hint className="chart-note">{t('telegram.privacy')}</Hint>
      {error && <p role="alert">{tMessage(error)}</p>}
    </Section>
  );
}

function AccountDetails({ account, setAccount }) {
  const { authorized, updateUser } = useAuth();
  const { t } = useTranslation('settings');
  const [form, setForm] = useState({ name: account.name, email: account.email, currentPassword: '' });
  const [result, setResult] = useState({ message: '', fields: {}, ok: '' });
  const [busy, setBusy] = useState(false);
  const emailChanged = form.email.trim().toLowerCase() !== account.email.toLowerCase();
  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setResult({ message: '', fields: {}, ok: '' });
    try {
      const data = await updateAccount(authorized, form);
      setAccount(data);
      updateUser({ name: data.name });
      setForm({ name: data.name, email: data.email, currentPassword: '' });
      setResult({ message: '', fields: {}, ok: t('common:saved') });
    } catch (error) {
      setResult({ message: error.message, fields: error.fields || {}, ok: '' });
    } finally { setBusy(false); }
  }
  return (
    <Section icon={UserRound} title={t('account.title')} className="settings-half">
      <form onSubmit={submit} noValidate>
        <fieldset disabled={busy}>
          <FormErrors message={result.message} fields={result.fields} />
          <label>{t('common:fields.name')}<input value={form.name} autoComplete="name" aria-invalid={Boolean(result.fields.name)}
            onChange={e => setForm({ ...form, name: e.target.value })} /></label>
          <label>{t('common:fields.email')}<input type="email" value={form.email} autoComplete="email" aria-invalid={Boolean(result.fields.email)}
            onChange={e => setForm({ ...form, email: e.target.value })} /></label>
          {emailChanged && (
            <label>{t('account.passwordForEmail')}
              <input type="password" value={form.currentPassword} autoComplete="current-password"
                aria-invalid={Boolean(result.fields.currentPassword)}
                onChange={e => setForm({ ...form, currentPassword: e.target.value })} /></label>
          )}
          <div className="settings-row">
            <button type="submit" className="btn-secondary">{t('common:save')}</button>
            {result.ok && <span role="status" className="settings-ok">{result.ok}</span>}
          </div>
        </fieldset>
      </form>
    </Section>
  );
}

function Password() {
  const { authorized, updateUser } = useAuth();
  const { t } = useTranslation('settings');
  const empty = { currentPassword: '', newPassword: '' };
  const [form, setForm] = useState(empty);
  const [result, setResult] = useState({ message: '', fields: {}, ok: '' });
  const [busy, setBusy] = useState(false);
  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setResult({ message: '', fields: {}, ok: '' });
    try {
      const data = await changePassword(authorized, form);
      // Der Server meldet alle anderen Geräte ab; dieses Gerät bekommt ein neues Token
      if (typeof data?.token === 'string') updateUser({ token: data.token });
      setForm(empty);
      setResult({ message: '', fields: {}, ok: t('password.changed') });
    } catch (error) {
      setResult({ message: error.message, fields: error.fields || {}, ok: '' });
    } finally { setBusy(false); }
  }
  return (
    <Section icon={KeyRound} title={t('common:fields.password')} className="settings-half">
      <form onSubmit={submit} noValidate>
        <fieldset disabled={busy}>
          <FormErrors message={result.message} fields={result.fields} />
          <label>{t('common:fields.currentPassword')}<input type="password" value={form.currentPassword} autoComplete="current-password"
            aria-invalid={Boolean(result.fields.currentPassword)}
            onChange={e => setForm({ ...form, currentPassword: e.target.value })} /></label>
          <label>{t('common:fields.newPassword')}<input type="password" value={form.newPassword} autoComplete="new-password"
            aria-invalid={Boolean(result.fields.newPassword)}
            onChange={e => setForm({ ...form, newPassword: e.target.value })} /></label>
          <p className="chart-note">{t('password.rules')}</p>
          <div className="settings-row">
            <button type="submit" className="btn-secondary">{t('password.submit')}</button>
            {result.ok && <span role="status" className="settings-ok">{result.ok}</span>}
          </div>
        </fieldset>
      </form>
    </Section>
  );
}

function Export() {
  const { authorized } = useAuth();
  const { t } = useTranslation('settings');
  const [state, setState] = useState({ busy: false, message: '' });
  async function download() {
    setState({ busy: true, message: '' });
    try {
      const training = await exportAccount(authorized);
      let nutrition;
      try { nutrition = await exportNutrition(authorized); } catch (e) { nutrition = { error: e.message }; }
      const file = { exportedAt: new Date().toISOString(), ...training, nutrition };
      const url = URL.createObjectURL(new Blob([JSON.stringify(file, null, 2)], { type: 'application/json' }));
      const a = document.createElement('a');
      a.href = url;
      a.download = `bebetter-export-${new Date().toISOString().slice(0, 10)}.json`;
      a.click();
      URL.revokeObjectURL(url);
      setState({ busy: false, message: nutrition.error ? t('export.withoutNutrition') : t('export.done') });
    } catch (e) {
      setState({ busy: false, message: e.message });
    }
  }
  return (
    <Section icon={Download} title={t('export.title')} className="settings-full">
      <p className="dash-muted">{t('export.text')}</p>
      <div className="settings-row">
        <button type="button" className="btn-secondary" disabled={state.busy} onClick={download}>
          {state.busy ? t('export.busy') : t('export.submit')}</button>
        {state.message && <span role="status" className="dash-muted">{tMessage(state.message)}</span>}
      </div>
    </Section>
  );
}

function DeleteAccount() {
  const { authorized, logout } = useAuth();
  const { t } = useTranslation('settings');
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function remove(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      await checkPassword(authorized, password);      // erst prüfen, dann im Ernährungsdienst löschen
      await deleteNutritionData(authorized);
      await deleteAccount(authorized, password);
      await logout();
      navigate('/login', { replace: true });
    } catch (err) {
      setError(err.fields?.password || err.message);
      setBusy(false);
    }
  }
  return (
    <Section icon={Trash2} title={t('delete.title')} className="settings-full settings-danger">
      <p className="dash-muted">{t('delete.text')}</p>
      {!open ? (
        <div><button type="button" className="btn-danger" onClick={() => setOpen(true)}>{t('delete.open')}</button></div>
      ) : (
        <form onSubmit={remove} noValidate className="delete-form">
          <fieldset disabled={busy}>
            <label>{t('delete.confirm')}
              <input type="password" value={password} autoComplete="current-password" aria-invalid={Boolean(error)}
                onChange={e => setPassword(e.target.value)} /></label>
            {error && <p role="alert">{tMessage(error)}</p>}
            <div className="settings-row">
              <button type="button" className="btn-secondary" onClick={() => { setOpen(false); setPassword(''); setError(''); }}>
                {t('common:cancel')}</button>
              <button type="submit" className="btn-danger" disabled={!password}>
                {busy ? t('delete.busy') : t('delete.submit')}</button>
            </div>
          </fieldset>
        </form>
      )}
    </Section>
  );
}

// Nur für vom Admin freigeschaltete Nutzer: eigenes Datum tageweise oder wochenweise vorstellen, zurückstellen
function Simulation() {
  const { authorized } = useAuth();
  const { refresh } = usePlan();
  const { t } = useTranslation('settings');
  const [state, setState] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  useEffect(() => { loadSimulation(authorized).then(setState).catch(() => {}); }, []);
  if (!state?.allowed) return null;
  async function run(action) {
    setBusy(true);
    setError('');
    try {
      await action(authorized);
      setState(await loadSimulation(authorized));
      refresh(true).catch(() => {});     // Trainingsplan an das neue Datum anpassen
    } catch (e) {
      setError(tMessage(e.message));
    } finally {
      setBusy(false);
    }
  }
  return (
    <Section icon={FastForward} title={t('simulation.title')} className="settings-full">
      <p className="dash-muted">{t('simulation.text')}</p>
      <p>{state.offsetDays > 0
        ? t('simulation.ahead', { date: longDate(state.date), days: state.offsetDays })
        : t('simulation.real')}</p>
      <div className="simulation-actions">
        <button type="button" className="btn-primary" disabled={busy} onClick={() => run(simulateNextDay)}>
          <FastForward size={16} aria-hidden="true" /> {t('simulation.day')}
        </button>
        <button type="button" className="btn-primary" disabled={busy} onClick={() => run(simulateNextWeek)}>
          <FastForward size={16} aria-hidden="true" /> {t('simulation.week')}
        </button>
        {state.offsetDays > 0 && (
          <button type="button" className="refresh-button" disabled={busy} onClick={() => run(resetSimulation)}>
            <RotateCcw size={16} aria-hidden="true" /> {t('simulation.back')}
          </button>
        )}
      </div>
      <p className="hint">{t('simulation.warning')}</p>
      {busy && <p role="status" className="dash-muted">{t('simulation.busy')}</p>}
      {error && <p role="alert">{error}</p>}
    </Section>
  );
}

// Problem melden oder Wunsch äußern: landet im Adminbereich unter „Support“
function Support() {
  const { authorized } = useAuth();
  const { t } = useTranslation('settings');
  const [type, setType] = useState('PROBLEM');
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [sent, setSent] = useState(false);
  const tooShort = message.trim().length < 5;
  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError('');
    setSent(false);
    try {
      await sendSupport(authorized, { type, message: message.trim() });
      setMessage('');
      setSent(true);
    } catch (e) {
      setError(tMessage(e.message));
    } finally {
      setBusy(false);
    }
  }
  return (
    <Section icon={LifeBuoy} title={t('support.title')} className="settings-full">
      <p className="dash-muted">{t('support.text')}</p>
      <form onSubmit={submit}>
        <div className="option-group" role="radiogroup" aria-label={t('support.type')}>
          <div className="option-chips">
            {['PROBLEM', 'WISH'].map(key => (
              <button key={key} type="button" role="radio" aria-checked={type === key}
                className={`option-chip${type === key ? ' is-active' : ''}`} onClick={() => setType(key)}>
                {t(`support.${key}`)}
              </button>
            ))}
          </div>
        </div>
        <label>
          <span className="visually-hidden">{t('support.message')}</span>
          <textarea rows={5} maxLength={2000} value={message} placeholder={t(`support.placeholder${type}`)}
            onChange={event => { setMessage(event.target.value); setSent(false); }} />
        </label>
        <div className="settings-row">
          <button type="submit" className="btn-primary" disabled={busy || tooShort}>
            <Send size={16} aria-hidden="true" /> {busy ? t('support.busy') : t('support.submit')}
          </button>
          <span className="hint">{message.length} / 2000</span>
        </div>
      </form>
      {sent && <p role="status">{t('support.sent')}</p>}
      {error && <p role="alert">{error}</p>}
    </Section>
  );
}

// Nur für Sub-Admins: der Haupt-Admin hat ein eigenes Admin-Login
function AdminAccess() {
  const { authorized } = useAuth();
  const { t } = useTranslation('settings');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function open() {
    setBusy(true);
    setError('');
    try {
      const { token } = await createAdminToken(authorized);
      openAdmin(token);          // sendet das Einmal-Token per POST an den Adminbereich
    } catch {
      setError(t('adminAccess.error'));
      setBusy(false);
    }
  }
  return (
    <Section icon={ShieldCheck} title={t('adminAccess.title')} className="settings-full">
      <p className="dash-muted">{t('adminAccess.text')}</p>
      <button type="button" className="btn-primary" disabled={busy} onClick={open}>
        {busy ? t('adminAccess.busy') : t('adminAccess.open')}
      </button>
      {error && <p role="alert">{error}</p>}
    </Section>
  );
}

export default function SettingsPage() {
  const { user, authorized } = useAuth();
  const { t } = useTranslation('settings');
  const [account, setAccount] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => {
    loadAccount(authorized).then(setAccount).catch(e => setError(e.message));
  }, [user.userId]);

  return (
    <div className="dashboard settings-page">
      <header className="settings-head">
        <Link className="back-link" to="/profile"><ArrowLeft size={18} aria-hidden="true" />{t('common:nav.profile')}</Link>
        <h1 className="dash-title">{t('title')}</h1>
      </header>
      {!account && !error && <p className="dash-status">{t('common:loading')}</p>}
      {error && <p role="alert" className="dash-status">{tMessage(error)}</p>}
      {account && (
        <>
          <Language account={account} setAccount={setAccount} />
          <Motion />
          {account.adminAccess && <AdminAccess />}
          <Simulation />
          <Support />
          <AiConsent />
          <Telegram />
          <AccountDetails account={account} setAccount={setAccount} />
          <Password />
          <Export />
          <DeleteAccount />
        </>
      )}
    </div>
  );
}
