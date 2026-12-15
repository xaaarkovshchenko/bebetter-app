// Designs der App (Namen wie AccountService.DESIGNS). Standard ist Liquid Glass (liquid-glass.css, gilt bei
// <html data-design="liquid-glass">); Night Lime ist das schlichte Design aus style.css; Weiß Neon und Weiß Glass sind helle Designs (light-designs.css).
export const THEMES = [
  { id: 'liquid-glass', name: 'Lime Glass', bg: '#1b2a3a', accent: '#a3ff12' },
  { id: 'white-neon', name: 'White Neon', bg: '#f2f5f8', accent: '#a3ff12' },
  { id: 'white-glass', name: 'White Glass', bg: '#dfe8f3', accent: '#a3ff12' },
  { id: 'night-lime', name: 'Night Lime', bg: '#080d12', accent: '#a3ff12' },
];

const KEY = 'bebetter.design';
const DEFAULT = THEMES[0].id;

// Setzt das Design am <html>-Element und merkt es sich im Browser (kein Aufblitzen beim Laden).
export function applyDesign(id) {
  const design = THEMES.some(t => t.id === id) ? id : DEFAULT;
  document.documentElement.dataset.design = design;
  try { localStorage.setItem(KEY, design); } catch { /* ohne Speicher gilt es bis zum Neuladen */ }
}

export function applySavedDesign() {
  let saved = null;
  try { saved = localStorage.getItem(KEY); } catch { /* egal */ }
  applyDesign(saved);
}
