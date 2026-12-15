import { Info } from 'lucide-react';
import { useTranslation } from 'react-i18next';

// Hinweis oder Erklärung, die erst per Klick aufgeht (nicht automatisch sichtbar)
export default function Hint({ label, className = '', children }) {
  const { t } = useTranslation();
  return (
    <details className={`hint-toggle ${className}`.trim()}>
      <summary>
        <Info size={15} aria-hidden="true" />
        <span>{label ?? t('common:hint')}</span>
      </summary>
      <div className="hint-body">{children}</div>
    </details>
  );
}
