import { useTranslation } from 'react-i18next';
import { ChevronRight, Lightbulb } from 'lucide-react';
import { formatNumber } from '../../utils/locale.js';
import { dayTip } from '../../utils/nutrition.js';

// Ein Hinweis für den Rest des Tages, aus den Zahlen berechnet (keine KI-Anfrage, keine Daten nach außen).
// Ein Tipp führt zu den Mahlzeitenideen.
export default function TipCard({ today, onIdeas }) {
  const { t } = useTranslation('nutrition');
  const tip = dayTip(today.eaten, today.targets.daily, today.entries.length > 0);
  const values = { protein: formatNumber(tip.protein ?? 0), kcal: formatNumber(tip.kcal ?? 0) };
  return (
    <button type="button" className="card tip-line" onClick={onIdeas} aria-label={`${t('tip.title')}: ${t(`tip.${tip.kind}`, values)}`}>
      <Lightbulb size={18} aria-hidden="true" />
      <span>{t(`tip.${tip.kind}`, values)}</span>
      <ChevronRight size={16} aria-hidden="true" className="tip-go" />
    </button>
  );
}
