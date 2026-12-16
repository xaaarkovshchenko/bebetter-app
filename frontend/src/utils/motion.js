// Hilfen für Animationen: Bewegung nur, wenn das Gerät nicht „Bewegung reduzieren“ verlangt.

export function prefersReducedMotion() {
  try {
    return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  } catch {
    return false;
  }
}

// Weich auslaufend: schnell los, sanft am Ziel
export const easeOutCubic = t => 1 - Math.pow(1 - t, 3);

// Zwischenwert beim Hochzählen; progress 0…1
export function countFrame(from, to, progress) {
  const p = Math.min(1, Math.max(0, progress));
  return from + (to - from) * easeOutCubic(p);
}
