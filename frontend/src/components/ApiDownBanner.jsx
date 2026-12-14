import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
// KI-Log Nr. 13
const TEXTS = {
  'Exercises could not be loaded.':
    'Exercises are currently unavailable. Your profile is saved. Please try again later.',
  'Profile not found.': 'Please complete your profile first.',
  'Plan week is not current.': 'The plan could not be updated yet. Please try again.',
};

export default function ApiDownBanner({ missing, error, busy, retry }) {
  const { t } = useTranslation('training');
  if (!missing && !error) return null;
  // missing: Plan stammt noch aus der Zeit vor dem eigenen Übungskatalog
  const text = tMessage(TEXTS[error] || error) || t('banner.older');
  return (
    <aside role="alert" className="form-errors">
      <p>{text}</p>
      <button type="button" disabled={busy} onClick={retry}>{t('banner.retry')}</button>
      {error === 'Profile not found.' && <> {' '}<Link to="/onboarding">{t('banner.goProfile')}</Link></>}
    </aside>
  );
}