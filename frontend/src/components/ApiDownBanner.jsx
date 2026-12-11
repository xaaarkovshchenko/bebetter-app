import { Link } from 'react-router-dom';
// KI-Log Nr. 13
const TEXTS = {
  'Exercises could not be loaded.':
    'Exercises are currently unavailable. Your profile is saved. Please try again later.',
  'Profile not found.': 'Please complete your profile first.',
  'Plan week is not current.': 'The plan could not be updated yet. Please try again.',
};

export default function ApiDownBanner({ missing, error, busy, retry }) {
  if (!missing && !error) return null;
  // missing: Plan stammt noch aus der Zeit vor dem eigenen Übungskatalog
  const text = TEXTS[error] || error
    || 'This week still uses exercises from an older plan version. From next Monday your plan '
      + 'comes from the new exercise catalog.';
  return (
    <aside role="alert" className="form-errors">
      <p>{text}</p>
      <button type="button" disabled={busy} onClick={retry}>Try again</button>
      {error === 'Profile not found.' && <> {' '}<Link to="/onboarding">Go to profile</Link></>}
    </aside>
  );
}