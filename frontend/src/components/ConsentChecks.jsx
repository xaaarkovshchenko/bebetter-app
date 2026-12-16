import { Link } from 'react-router-dom';
import { Trans, useTranslation } from 'react-i18next';

// Die zwei Pflicht-Häkchen (nie vorausgewählt): bei der Registrierung und in der Abfrage nach dem Login.
// Links öffnen in einem neuen Tab, damit Eingaben erhalten bleiben.
export default function ConsentChecks({ value, onChange, errors = {} }) {
  const { t } = useTranslation('legal');
  const toggle = field => event => onChange({ ...value, [field]: event.target.checked });
  return (
    <div className="consent-checks">
      <label className="consent-check" aria-invalid={Boolean(errors.terms)}>
        <input type="checkbox" checked={value.acceptTerms} onChange={toggle('acceptTerms')} />
        <span>
          <Trans t={t} i18nKey="register.terms" components={{
            terms: <Link to="/nutzungsbedingungen" target="_blank" rel="noreferrer" />,
            privacy: <Link to="/datenschutz" target="_blank" rel="noreferrer" />,
          }} />
        </span>
      </label>
      <label className="consent-check" aria-invalid={Boolean(errors.healthConsent)}>
        <input type="checkbox" checked={value.healthConsent} onChange={toggle('healthConsent')} />
        <span>{t('register.health')}</span>
      </label>
    </div>
  );
}
