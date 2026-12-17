import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Droplet, Minus, Plus } from 'lucide-react';
import { tMessage } from '../../i18n/index.js';
import { setWater } from '../../api/nutrition.js';
import { WATER_GOAL } from '../../utils/nutrition.js';

// Wasser-Zähler: Gläser von heute, Änderung sofort sichtbar und im Hintergrund gespeichert
export default function Water({ authorized, glasses }) {
  const { t } = useTranslation('nutrition');
  const [count, setCount] = useState(glasses);
  const [error, setError] = useState('');
  useEffect(() => setCount(glasses), [glasses]);

  async function change(delta) {
    const next = Math.max(0, Math.min(30, count + delta));
    if (next === count) return;
    setCount(next);
    setError('');
    try {
      await setWater(authorized, next);
    } catch (e) {
      setCount(count);
      setError(tMessage(e.message));
    }
  }

  const cups = Math.max(WATER_GOAL, count);
  return (
    <div className="water">
      <Droplet size={18} aria-hidden="true" />
      <span className="water-label" aria-live="polite">{t('water.label', { count, goal: WATER_GOAL })}</span>
      <span className="water-cups" aria-hidden="true">
        {Array.from({ length: cups }, (_, i) => <i key={i} className={i < count ? 'is-full' : ''} />)}
      </span>
      <button type="button" className="round-button" aria-label={t('water.less')} disabled={count === 0}
        onClick={() => change(-1)}><Minus size={16} aria-hidden="true" /></button>
      <button type="button" className="round-button" aria-label={t('water.more')} onClick={() => change(1)}>
        <Plus size={16} aria-hidden="true" /></button>
      {error && <p role="alert" className="form-errors">{error}</p>}
    </div>
  );
}
