import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import FormErrors from '../components/FormErrors.jsx'
import { useAuth } from '../context/AuthContext.jsx'
import { validateEmail } from '../utils/validation.js'
import { useSearchParams } from 'react-router-dom';
import { openAdmin } from '../api/adminSso.js';
import { Lock, Mail } from 'lucide-react';
import AuthField from '../components/AuthField.jsx';
import { useTranslation } from 'react-i18next';
// KI-Log Nr. 9, 11, 13, 19
export default function LoginPage() {
    const { login } = useAuth()
    const { t } = useTranslation('auth')
    const navigate = useNavigate()
    const location = useLocation()
    const justRegistered = location.state?.registered === true

    const [form, setForm] = useState({ email: '', password: '' })
    const [fields, setFields] = useState({})
    const [message, setMessage] = useState('')
    const [busy, setBusy] = useState(false)
    const [params] = useSearchParams();

    function update(field) {
        return (event) =>
            setForm({ ...form, [field]: event.target.value })
    }

    async function handleSubmit(event) {
        event.preventDefault()
        setMessage('')

        const errors = {}
        const emailError = validateEmail(form.email)

        if (emailError) errors.email = emailError

        if (!form.password) {
            errors.password = 'Please enter your password.'
        }

        setFields(errors)

        if (Object.keys(errors).length > 0) return

        setBusy(true)

        try {
            const session = await login(form.email, form.password);

            if (session.role === 'ADMIN') {
                openAdmin(session.token);
                return;
            }

            navigate(session.profileCompleted ? '/home' : '/onboarding');
        } catch (error) {
            setMessage(error.message);
        } finally {
            setBusy(false);
        }
    }

    return (
        <section className="card auth-card">
            <header className="auth-card-header">
                <h2>{t('login.title')}</h2>
                <p>{t('login.intro')}</p>
            </header>

            {params.get('loggedOut') === '1' && <p role="status">{t('login.adminLoggedOut')}</p>}
            {params.get('adminError') === '1' && (<p role="alert">{t('login.adminFailed')}</p>)}

            {justRegistered && (
                <p className="success">
                    {t('login.registered')}
                </p>
            )}

            <FormErrors message={message} fields={fields} />

            <form onSubmit={handleSubmit} noValidate>
                <fieldset disabled={busy}>
                    <AuthField
                        label={t('common:fields.email')}
                        icon={Mail}
                        type="email"
                        value={form.email}
                        onChange={update('email')}
                        autoComplete="email"
                        placeholder={t('emailPlaceholder')}
                        aria-invalid={Boolean(fields.email)}
                    />

                    <AuthField
                        label={t('common:fields.password')}
                        icon={Lock}
                        type="password"
                        reveal
                        value={form.password}
                        onChange={update('password')}
                        autoComplete="current-password"
                        placeholder={t('login.passwordPlaceholder')}
                        aria-invalid={Boolean(fields.password)}
                    />

                    <button type="submit" className="btn-primary auth-submit">
                        {busy ? t('login.busy') : t('login.submit')}
                    </button>
                </fieldset>
            </form>

            <p className="auth-switch">
                {t('login.noAccount')} <Link to="/register">{t('register.title')}</Link>
            </p>
        </section>
    )
}