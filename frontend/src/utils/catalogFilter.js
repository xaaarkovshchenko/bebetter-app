// Filter und Texte für die Katalogseite
export const EQUIPMENT_LABELS = {
  barbell: 'Barbell',
  dumbbell: 'Dumbbells',
  machine: 'Machine',
  cable: 'Cable',
  kettlebell: 'Kettlebell',
  bodyweight: 'Bodyweight',
};

export const EMPTY_FILTER = {
  query: '', group: 'all', equipment: 'all', level: 'all', favoritesOnly: false, fitsOnly: false,
};

function normalize(text) {
  return (text ?? '').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
}

// Alle Suchwörter müssen im Namen vorkommen ("db press" findet nichts, "bench press" schon)
export function filterCatalog(items, filter = EMPTY_FILTER) {
  const words = normalize(filter.query).split(' ').filter(Boolean);
  return (items ?? []).filter(item => {
    const name = normalize(item.name);
    if (words.some(w => !name.includes(w))) return false;
    if (filter.group !== 'all' && item.muscleGroup !== filter.group) return false;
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

export function activeFilterCount(filter) {
  return Object.entries(EMPTY_FILTER).filter(([k, v]) => filter[k] !== v).length;
}
