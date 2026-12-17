// Animationen: an, solange weder das Gerät („Bewegung reduzieren“) noch der Schalter in den
// Einstellungen sie abschaltet. Der Schalter gilt pro Gerät (localStorage), wie „Bewegung reduzieren“.

export const MOTION_KEY = 'bebetter.motion';

function systemReduced() {
  try {
    return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  } catch {
    return false;
  }
}

// Schalter aus den Einstellungen; Standard: an
export function motionSetting() {
  try {
    return localStorage.getItem(MOTION_KEY) !== 'off';
  } catch {
    return true;
  }
}

// Setzt <html data-motion="on|off"> (motion.css schaltet bei „off“ alles ab) und merkt es sich.
export function applyMotion(on) {
  document.documentElement.dataset.motion = on ? 'on' : 'off';
  try { localStorage.setItem(MOTION_KEY, on ? 'on' : 'off'); } catch { /* gilt bis zum Neuladen */ }
}

export function applySavedMotion() {
  document.documentElement.dataset.motion = motionSetting() ? 'on' : 'off';
}

// true = keine Bewegung (Gerät oder Schalter)
export function prefersReducedMotion() {
  if (typeof document !== 'undefined' && document.documentElement.dataset.motion === 'off') return true;
  return systemReduced();
}

// Weich auslaufend: schnell los, sanft am Ziel
export const easeOutCubic = t => 1 - Math.pow(1 - t, 3);

// Zwischenwert beim Hochzählen; progress 0…1
export function countFrame(from, to, progress) {
  const p = Math.min(1, Math.max(0, progress));
  return from + (to - from) * easeOutCubic(p);
}
