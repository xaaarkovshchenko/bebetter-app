import { useTranslation } from 'react-i18next';
import { statusLabel } from '../utils/planSummary.js';
// KI-Log Nr. 16
export default function SessionStatus({ session }) {
  const { t } = useTranslation('training');
  return (
    <>
      <p><strong>{statusLabel(session.status)}</strong></p>
      {session.carried && <p>{t('card.carriedLong')}</p>}
    </>
  );
}