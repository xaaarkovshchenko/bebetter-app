import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, Bot, Download, KeyRound, Scale, Trash2, UserRound } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import {
  changePassword, checkPassword, deleteAccount, exportAccount, loadAccount, updateAccount, updateSettings,
} from '../api/account.js';
import {
  deleteNutritionData, exportNutrition, giveAiConsent, loadNutritionStatus, withdrawAiConsent,
} from '../api/nutrition.js';
import FormErrors from '../components/FormErrors.jsx';

const longDate = iso => new Date(iso).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
const LABELS = { name: 'Name', email: 'Email', currentPassword: 'Current password', newPassword: 'New password',
  password: 'Password', units: 'Units' };

function Section({ icon: Icon, title, className = '', children }) {
  return (
    <section className={`dash-card settings-card ${className}`}>
      <div className="card-title"><Icon size={20} aria-hidden="true" /><h2>{title}</h2></div>
      {children}
    </section>
  );
}

function Units({ account, setAccount }) {
  const { authorized } = useAuth();
  const [error, setError] = useState('');
  async function choose(units) {
    setError('');
    try { setAccount(await updateSettings(authorized, { units })); } catch (e) { setError(e.message); }
  }
  return (
    <Section icon={Scale} title="Units" className="settings-half">
      <p className="dash-muted">Used on your profile for body weight and training volume. Saved values stay the same.</p>
      <div className="option-chips" role="group" aria-label="Units">
        {['kg', 'lb'].map(u => (
          <button key={u} type="button" className={`option-chip${account.units === u ? ' is-active' : ''}`}
            aria-pressed={account.units === u} onClick={() => choose(u)}>{u}</button>
        ))}
      </div>
      {error && <p role="alert">{error}</p>}
    </Section>
  );
}

function AiConsent() {
  const { authorized } = useAuth();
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
    <Section icon={Bot} title="AI notice & consent" className="settings-half">
      <p className="settings-note">Photo estimates and meal ideas in Nutrition are made with Google Gemini (free tier),
        with Groq as a backup. Both providers may use what is sent to improve their products. Only your answers, body
        data, goal and food photos are sent, never your name or email.</p>
      {!status && !error && <p className="dash-empty">Loading...</p>}
      {status && (status.consentGiven ? (
        <div className="settings-row">
          <span className="settings-ok">Agreed on {longDate(status.consentAt)}</span>
          <button type="button" className="btn-secondary" disabled={busy} onClick={() => run(withdrawAiConsent)}>
            Withdraw consent</button>
        </div>
      ) : (
        <div className="settings-row">
          <span className="dash-muted">Not agreed. AI features in Nutrition stay off.</span>
          <button type="button" className="btn-primary" disabled={busy} onClick={() => run(giveAiConsent)}>
            I understand and agree</button>
        </div>
      ))}
      {status?.consentGiven && <p className="chart-note">After withdrawing, AI features in Nutrition stop until you agree again. Your diary stays.</p>}
      {error && <p role="alert">{error}</p>}
    </Section>
  );
}

function AccountDetails({ account, setAccount }) {
  const { authorized, updateUser } = useAuth();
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
      setResult({ message: '', fields: {}, ok: 'Saved.' });
    } catch (error) {
      setResult({ message: error.message, fields: error.fields || {}, ok: '' });
    } finally { setBusy(false); }
  }
  return (
    <Section icon={UserRound} title="Account" className="settings-half">
      <form onSubmit={submit} noValidate>
        <fieldset disabled={busy}>
          <FormErrors message={result.message} fields={result.fields} labels={LABELS} />
          <label>Name<input value={form.name} autoComplete="name" aria-invalid={Boolean(result.fields.name)}
            onChange={e => setForm({ ...form, name: e.target.value })} /></label>
          <label>Email<input type="email" value={form.email} autoComplete="email" aria-invalid={Boolean(result.fields.email)}
            onChange={e => setForm({ ...form, email: e.target.value })} /></label>
          {emailChanged && (
            <label>Current password (needed for a new email)
              <input type="password" value={form.currentPassword} autoComplete="current-password"
                aria-invalid={Boolean(result.fields.currentPassword)}
                onChange={e => setForm({ ...form, currentPassword: e.target.value })} /></label>
          )}
          <div className="settings-row">
            <button type="submit" className="btn-secondary">Save</button>
            {result.ok && <span role="status" className="settings-ok">{result.ok}</span>}
          </div>
        </fieldset>
      </form>
    </Section>
  );
}

function Password() {
  const { authorized } = useAuth();
  const empty = { currentPassword: '', newPassword: '' };
  const [form, setForm] = useState(empty);
  const [result, setResult] = useState({ message: '', fields: {}, ok: '' });
  const [busy, setBusy] = useState(false);
  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setResult({ message: '', fields: {}, ok: '' });
    try {
      await changePassword(authorized, form);
      setForm(empty);
      setResult({ message: '', fields: {}, ok: 'Password changed.' });
    } catch (error) {
      setResult({ message: error.message, fields: error.fields || {}, ok: '' });
    } finally { setBusy(false); }
  }
  return (
    <Section icon={KeyRound} title="Password" className="settings-half">
      <form onSubmit={submit} noValidate>
        <fieldset disabled={busy}>
          <FormErrors message={result.message} fields={result.fields} labels={LABELS} />
          <label>Current password<input type="password" value={form.currentPassword} autoComplete="current-password"
            aria-invalid={Boolean(result.fields.currentPassword)}
            onChange={e => setForm({ ...form, currentPassword: e.target.value })} /></label>
          <label>New password<input type="password" value={form.newPassword} autoComplete="new-password"
            aria-invalid={Boolean(result.fields.newPassword)}
            onChange={e => setForm({ ...form, newPassword: e.target.value })} /></label>
          <p className="chart-note">At least 8 characters with an uppercase letter, a number and a special character.</p>
          <div className="settings-row">
            <button type="submit" className="btn-secondary">Change password</button>
            {result.ok && <span role="status" className="settings-ok">{result.ok}</span>}
          </div>
        </fieldset>
      </form>
    </Section>
  );
}

function Export() {
  const { authorized } = useAuth();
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
      setState({ busy: false, message: nutrition.error
        ? 'Downloaded, but without nutrition data: the nutrition service is not reachable.' : 'Downloaded.' });
    } catch (e) {
      setState({ busy: false, message: e.message });
    }
  }
  return (
    <Section icon={Download} title="Export my data" className="settings-full">
      <p className="dash-muted">One JSON file with your account, profile, body weight, progress photos, training plans,
        results, favorites and your nutrition diary.</p>
      <div className="settings-row">
        <button type="button" className="btn-secondary" disabled={state.busy} onClick={download}>
          {state.busy ? 'Preparing...' : 'Download (JSON)'}</button>
        {state.message && <span role="status" className="dash-muted">{state.message}</span>}
      </div>
    </Section>
  );
}

function DeleteAccount() {
  const { authorized, logout } = useAuth();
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
    <Section icon={Trash2} title="Delete account" className="settings-full settings-danger">
      <p className="dash-muted">Deletes your account, profile, body weight, progress photos, training plans, results,
        favorites, avatar and all nutrition data. This cannot be undone.</p>
      {!open ? (
        <div><button type="button" className="btn-danger" onClick={() => setOpen(true)}>Delete account...</button></div>
      ) : (
        <form onSubmit={remove} noValidate className="delete-form">
          <fieldset disabled={busy}>
            <label>Enter your password to confirm
              <input type="password" value={password} autoComplete="current-password" aria-invalid={Boolean(error)}
                onChange={e => setPassword(e.target.value)} /></label>
            {error && <p role="alert">{error}</p>}
            <div className="settings-row">
              <button type="button" className="btn-secondary" onClick={() => { setOpen(false); setPassword(''); setError(''); }}>
                Cancel</button>
              <button type="submit" className="btn-danger" disabled={!password}>
                {busy ? 'Deleting...' : 'Delete my account for good'}</button>
            </div>
          </fieldset>
        </form>
      )}
    </Section>
  );
}

export default function SettingsPage() {
  const { user, authorized } = useAuth();
  const [account, setAccount] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => {
    loadAccount(authorized).then(setAccount).catch(e => setError(e.message));
  }, [user.userId]);

  return (
    <div className="dashboard settings-page">
      <header className="settings-head">
        <Link className="back-link" to="/profile"><ArrowLeft size={18} aria-hidden="true" />Profile</Link>
        <h1 className="dash-title">Settings</h1>
      </header>
      {!account && !error && <p className="dash-status">Loading...</p>}
      {error && <p role="alert" className="dash-status">{error}</p>}
      {account && (
        <>
          <Units account={account} setAccount={setAccount} />
          <AiConsent />
          <AccountDetails account={account} setAccount={setAccount} />
          <Password />
          <Export />
          <DeleteAccount />
        </>
      )}
    </div>
  );
}
