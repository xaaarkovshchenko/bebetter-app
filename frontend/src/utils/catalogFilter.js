// Filter und Texte für die Katalogseite
import i18n from '../i18n/index.js';
import { locale } from './locale.js';

// Anzeigename der Ausstattung in der aktuellen Sprache (unbekannte Werte: großgeschrieben wie geliefert)
export function equipmentName(code) {
  if (!code) return '';
  return i18n.t(`common:exerciseEquipment.${code}`, { defaultValue: code[0].toUpperCase() + code.slice(1) });
}

export const EQUIPMENT_LABELS = {
  barbell: 'Barbell',
  dumbbell: 'Dumbbells',
  machine: 'Machine',
  cable: 'Cable',
  kettlebell: 'Kettlebell',
  bodyweight: 'Bodyweight',
};

// Grobe Muskelbereiche für die Chips (Beine und Arme fassen zwei Gruppen zusammen)
export const MUSCLE_CATEGORIES = [
  { key: 'all', label: 'All', groups: null },
  { key: 'chest', label: 'Chest', groups: ['chest'] },
  { key: 'back', label: 'Back', groups: ['back'] },
  { key: 'legs', label: 'Legs', groups: ['quads', 'glutes_hamstrings'] },
  { key: 'shoulders', label: 'Shoulders', groups: ['shoulders'] },
  { key: 'arms', label: 'Arms', groups: ['biceps', 'triceps'] },
  { key: 'core', label: 'Core', groups: ['core'] },
];

export function inCategory(muscleGroup, category) {
  const c = MUSCLE_CATEGORIES.find(x => x.key === category);
  return !c || !c.groups || c.groups.includes(muscleGroup);
}

export const EMPTY_FILTER = {
  query: '', category: 'all', equipment: 'all', level: 'all', favoritesOnly: false, fitsOnly: false,
};

// Filter im aufklappbaren Bereich (ohne Suche und Muskel-Chips)
export const PANEL_KEYS = ['equipment', 'level', 'favoritesOnly', 'fitsOnly'];

export function matchesQuery(name, query) {
  const words = normalize(query).split(' ').filter(Boolean);
  const text = normalize(name);
  return words.every(w => text.includes(w));
}

function normalize(text) {
  return (text ?? '').toLowerCase().replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
}

// Alle Suchwörter müssen im Namen vorkommen ("db press" findet nichts, "bench press" schon)
export function filterCatalog(items, filter = EMPTY_FILTER) {
  return (items ?? []).filter(item => {
    if (!matchesQuery(`${item.name ?? ''} ${item.nameEn ?? ''}`, filter.query)) return false;
    if (!inCategory(item.muscleGroup, filter.category)) return false;
    if (filter.equipment !== 'all' && item.equipment !== filter.equipment) return false;
    if (filter.level === 'beginner' && item.advancedOnly) return false;
    if (filter.level === 'advanced' && !item.advancedOnly) return false;
    if (filter.favoritesOnly && !item.favorite) return false;
    if (filter.fitsOnly && !item.fits) return false;
    return true;
  });
}

// Gruppiert nach Muskelgruppe, Reihenfolge wie im Katalog
export function groupByMuscle(items) {
  const groups = new Map();
  for (const item of items ?? []) {
    if (!groups.has(item.muscleGroup)) groups.set(item.muscleGroup, []);
    groups.get(item.muscleGroup).push(item);
  }
  return [...groups.entries()];
}

export function activeFilterCount(filter, keys = Object.keys(EMPTY_FILTER)) {
  return keys.filter(k => filter[k] !== EMPTY_FILTER[k]).length;
}

// Bestleistungen sortieren: most (am häufigsten trainiert), recent (zuletzt trainiert), name
export function sortRecords(records, sort = 'most') {
  const list = [...(records ?? [])];
  const byName = (a, b) => (a.name ?? a.exerciseId).localeCompare(b.name ?? b.exerciseId, locale());
  const lastDate = r => r.last?.date ?? '';
  if (sort === 'name') return list.sort(byName);
  if (sort === 'recent') return list.sort((a, b) => lastDate(b).localeCompare(lastDate(a)) || byName(a, b));
  return list.sort((a, b) => (b.trainings ?? 0) - (a.trainings ?? 0)
    || lastDate(b).localeCompare(lastDate(a)) || byName(a, b));
}
