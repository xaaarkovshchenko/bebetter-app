import { useEffect, useState } from 'react';
import { Star } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { addFavorite, removeFavorite } from '../api/plan.js';

// Stern: Übung als Lieblingsübung merken (erscheint bei Alternativen zuerst)
export default function FavoriteButton({ exerciseId, favorite, label, onChanged, className = '' }) {
  const { authorized } = useAuth();
  const [on, setOn] = useState(Boolean(favorite));
  const [pending, setPending] = useState(false);
  useEffect(() => setOn(Boolean(favorite)), [favorite]);

  async function toggle(event) {
    event.stopPropagation();
    const next = !on;
    setOn(next);
    setPending(true);
    try {
      await (next ? addFavorite : removeFavorite)(authorized, exerciseId);
      await onChanged?.(next);
    } catch {
      setOn(!next);
    } finally {
      setPending(false);
    }
  }

  return (
    <button type="button" className={`favorite-star${on ? ' is-favorite' : ''} ${className}`.trim()}
      onClick={toggle} disabled={pending} aria-pressed={on}
      aria-label={on ? `Remove ${label} from favorites` : `Add ${label} to favorites`}
      title={on ? 'Favorite exercise' : 'Add to favorites'}>
      <Star size={18} aria-hidden="true" fill={on ? 'currentColor' : 'none'} />
    </button>
  );
}
