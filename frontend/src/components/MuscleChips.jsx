import { BicepsFlexed, Footprints, LayoutGrid } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { MUSCLE_CATEGORIES } from '../utils/catalogFilter.js';

// Eigene Linien-Icons im Stil von lucide (24 × 24, Strichstärke 2)
function Svg({ children, size = 20 }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor"
      strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      {children}
    </svg>
  );
}

const ICONS = {
  all: () => <LayoutGrid size={20} aria-hidden="true" />,
  chest: () => (
    <Svg>
      <path d="M12 7c-2-2-6-2.5-8-.5C2.5 8 3 12 5 14c2 2 5.5 1.5 7-.5 1.5 2 5 2.5 7 .5 2-2 2.5-6 1-7.5-2-2-6-1.5-8 .5Z" />
      <path d="M12 7v6.5" />
    </Svg>
  ),
  back: () => (
    <Svg>
      <path d="M8 3 4 6l2 5-1 9h14l-1-9 2-5-4-3" />
      <path d="M8 3c1 2 2.5 3 4 3s3-1 4-3" />
      <path d="M12 9v9" />
    </Svg>
  ),
  legs: () => <Footprints size={20} aria-hidden="true" />,
  shoulders: () => (
    <Svg>
      <circle cx="12" cy="5" r="2.5" />
      <path d="M4 20v-5a5 5 0 0 1 3.5-4.8L12 9l4.5 1.2A5 5 0 0 1 20 15v5" />
      <path d="M8 20v-4M16 20v-4" />
    </Svg>
  ),
  arms: () => <BicepsFlexed size={20} aria-hidden="true" />,
  core: () => (
    <Svg>
      <rect x="7" y="3" width="10" height="18" rx="4" />
      <path d="M12 3v18M7 9h10M7 15h10" />
    </Svg>
  ),
};

// Symbol eines Muskelbereichs (auch in der Startseiten-Karte „Sätze pro Muskelgruppe“)
export function MuscleIcon({ group }) {
  const Icon = ICONS[group];
  return Icon ? <Icon /> : null;
}

// Chips für die Muskelbereiche (Katalog und Bestleistungen)
export default function MuscleChips({ value, onChange, counts }) {
  const { t } = useTranslation();
  return (
    <div className="muscle-chips" role="radiogroup" aria-label={t('exercise.muscleGroup', { ns: 'training' })}>
      {MUSCLE_CATEGORIES.map(c => {
        const Icon = ICONS[c.key];
        const active = value === c.key;
        return (
          <button key={c.key} type="button" role="radio" aria-checked={active}
            className={`muscle-chip${active ? ' is-active' : ''}`} onClick={() => onChange(c.key)}>
            <Icon />
            <span>{t(`category.${c.key}`)}</span>
            {counts && <small>{counts[c.key] ?? 0}</small>}
          </button>
        );
      })}
    </div>
  );
}
