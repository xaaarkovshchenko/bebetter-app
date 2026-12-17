import { useEffect, useRef, useState } from 'react';
import { countFrame, prefersReducedMotion } from '../utils/motion.js';

// Zahl zählt beim ersten Anzeigen von 0 hoch, bei Änderungen vom alten zum neuen Wert.
// format: macht aus der Zahl den angezeigten Text (z. B. Tausenderpunkte).
// Bei „Bewegung reduzieren“ steht sofort der Endwert da.
export default function CountUp({ value, format = String, duration = 700 }) {
  const target = Number(value) || 0;
  const [shown, setShown] = useState(() => (prefersReducedMotion() ? target : 0));
  const current = useRef(shown);

  useEffect(() => {
    const from = current.current;
    if (from === target || prefersReducedMotion()) {
      current.current = target;
      setShown(target);
      return undefined;
    }
    let frame;
    const start = performance.now();
    const step = now => {
      const progress = (now - start) / duration;
      const next = countFrame(from, target, progress);
      current.current = next;
      setShown(next);
      if (progress < 1) frame = requestAnimationFrame(step);
    };
    frame = requestAnimationFrame(step);
    return () => cancelAnimationFrame(frame);
  }, [target, duration]);

  return format(shown);
}
