import { useTranslation } from 'react-i18next';
import { ChevronRight, Sparkles } from 'lucide-react';
import { formatNumber } from '../../utils/locale.js';
import { dayTip } from '../../utils/nutrition.js';

// Ein Hinweis für den Rest des Tages, aus den Zahlen berechnet (keine KI-Anfrage, keine Daten nach außen).
// Ein Tipp führt zu den Mahlzeitenideen.
export default function TipCard({ today, onIdeas }) {
  const { t } = useTranslation('nutrition');
  const tip = dayTip(today.eaten, today.targets.daily, today.entries.length > 0);
  const values = { protein: formatNumber(tip.protein ?? 0), kcal: formatNumber(tip.kcal ?? 0) };
  const text = t(`tip.${tip.kind}`, values);
  const parts = text.split(/(\d[\d.,\u00a0]*\s?(?:g|kcal|г|ккал))/);
  return (
    <button type="button" className="card tip-line" onClick={onIdeas} aria-label={`${t('tip.title')}: ${text}`}>
      <Sparkles size={18} aria-hidden="true" />
      <span>{parts.map((x, i) => (i % 2 ? <b key={i}>{x}</b> : x))}</span>
      <ChevronRight size={16} aria-hidden="true" className="tip-go" />
    </button>
  );
}
