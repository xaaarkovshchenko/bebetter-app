import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { registerUser } from '../api/auth.js'
import { Lock, Mail, User } from 'lucide-react'
import AuthField from '../components/AuthField.jsx'
import FormErrors from '../components/FormErrors.jsx'
import { NAME_MAX_LENGTH, passwordChecks, registrationErrors } from '../utils/validation.js'
import { Trans, useTranslation } from 'react-i18next'
import { tMessage } from '../i18n/index.js'
// KI-Log Nr. 9, 11
export default function RegisterPage() {
  const navigate = useNavigate()
  const { t } = useTranslation('auth')
  const [form, setForm] = useState({ name: '', email: '', password: '', confirm: '', acceptTerms: false, healthConsent: false })
  const [fields, setFields] = useState({})
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)

  function update(field) {
    return (event) => setForm({ ...form, [field]: event.target.value })
  }

  function toggle(field) {
    return (event) => setForm({ ...form, [field]: event.target.checked })
  }

  async function handleSubmit(event) {
    event.preventDefault()
    setMessage('')
    const errors = registrationErrors(form)
    setFields(errors)
    if (Object.keys(errors).length > 0) return

    setBusy(true)
    try {
      await registerUser({ name: form.name.trim(), email: form.email.trim(), password: form.password,
        acceptTerms: form.acceptTerms, healthConsent: form.healthConsent })
      navigate('/login', { state: { registered: true } })
    } catch (error) {
      setMessage(error.message)
      setFields(error.fields ?? {})
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="card auth-card">
      <header className="auth-card-header">
        <h2>{t('register.title')}</h2>
        <p>{t('register.intro')}</p>
      </header>
      <FormErrors message={message} fields={fields} />
      <form onSubmit={handleSubmit} noValidate>
        <fieldset disabled={busy}>
          <AuthField label={t('common:fields.name')} icon={User} type="text" value={form.name} onChange={update('name')}
            maxLength={NAME_MAX_LENGTH} autoComplete="name" placeholder={t('register.namePlaceholder')}
            aria-invalid={Boolean(fields.name)} />
          <AuthField label={t('common:fields.email')} icon={Mail} type="email" value={form.email} onChange={update('email')}
            autoComplete="email" placeholder={t('emailPlaceholder')} aria-invalid={Boolean(fields.email)} />
          <AuthField label={t('common:fields.password')} icon={Lock} type="password" reveal value={form.password}
            onChange={update('password')} autoComplete="new-password" placeholder={t('register.passwordPlaceholder')}
            aria-invalid={Boolean(fields.password)} />
          <ul className="password-checks">
            {passwordChecks(form.password).map((check) => (
              <li key={check.label} className={check.ok ? 'ok' : ''}>
                {check.ok ? '✓' : '○'} {tMessage(check.label)}
              </li>
            ))}
          </ul>
          <AuthField label={t('common:fields.confirm')} icon={Lock} type="password" reveal value={form.confirm}
            onChange={update('confirm')} autoComplete="new-password" placeholder={t('register.confirmPlaceholder')}
            aria-invalid={Boolean(fields.confirm)} />
          {/* Pflicht-Zustimmungen (nicht vorausgewählt); Links öffnen in neuem Tab, damit das Formular bleibt */}
          <div className="consent-checks">
            <label className="consent-check" aria-invalid={Boolean(fields.terms)}>
              <input type="checkbox" checked={form.acceptTerms} onChange={toggle('acceptTerms')} />
              <span>
                <Trans t={t} i18nKey="legal:register.terms" components={{
                  terms: <Link to="/nutzungsbedingungen" target="_blank" rel="noreferrer" />,
                  privacy: <Link to="/datenschutz" target="_blank" rel="noreferrer" />,
                }} />
              </span>
            </label>
            <label className="consent-check" aria-invalid={Boolean(fields.healthConsent)}>
              <input type="checkbox" checked={form.healthConsent} onChange={toggle('healthConsent')} />
              <span>{t('legal:register.health')}</span>
            </label>
          </div>
          <button type="submit" className="btn-primary auth-submit">{busy ? t('register.busy') : t('register.submit')}</button>
        </fieldset>
      </form>
      <p className="auth-switch">{t('register.haveAccount')} <Link to="/login">{t('login.submit')}</Link></p>
    </section>
  )
}