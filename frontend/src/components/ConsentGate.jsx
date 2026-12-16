import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ShieldCheck } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../context/AuthContext.jsx';
import { saveConsents } from '../api/account.js';
import ConsentChecks from './ConsentChecks.jsx';
import FormErrors from './FormErrors.jsx';
import { consentErrors } from '../utils/validation.js';

// Wie in großen Apps: Fehlt die Zustimmung in der aktuellen Fassung (ältere Konten oder geänderte Texte),
// erscheint nach dem Login diese Seite statt der App. Einstellungen (Daten herunterladen, Konto löschen)
// und die Rechtsseiten bleiben erreichbar.
export default function ConsentGate() {
  const { t } = useTranslation('legal');
  const { authorized, updateUser, logout } = useAuth();
  const [form, setForm] = useState({ acceptTerms: false, healthConsent: false });
  const [fields, setFields] = useState({});
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setMessage('');
    const errors = consentErrors(form);
    setFields(errors);
    if (Object.keys(errors).length > 0) return;
    setBusy(true);
    try {
      await saveConsents(authorized, form);
      updateUser({ consentRequired: false });
    } catch (e) {
      setMessage(e.message);
      setFields(e.fields ?? {});
      setBusy(false);
    }
  }

  return (
    <section className="card consent-gate" aria-labelledby="consent-gate-title">
      <ShieldCheck size={36} aria-hidden="true" className="consent-gate-icon" />
      <h1 id="consent-gate-title">{t('gate.title')}</h1>
      <p className="dash-muted">{t('gate.text')}</p>
      <FormErrors message={message} fields={fields} />
      <form onSubmit={submit} noValidate>
        <fieldset disabled={busy}>
          <ConsentChecks value={form} onChange={setForm} errors={fields} />
          <button type="submit" className="btn-primary consent-gate-submit">{busy ? t('gate.busy') : t('gate.submit')}</button>
        </fieldset>
      </form>
      <p className="consent-gate-alt">
        {t('gate.alternative')} <Link to="/profile/settings">{t('gate.settings')}</Link>
        {' · '}
        <button type="button" className="legal-toggle" onClick={logout}>{t('gate.logout')}</button>
      </p>
    </section>
  );
}
