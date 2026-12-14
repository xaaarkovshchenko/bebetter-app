// Hilfen für die Pexels-Bildersuche (ohne React, damit testbar)

export const MAX_QUERY_LENGTH = 80;

export function cleanQuery(query) {
  return String(query ?? '').trim().replace(/\s+/g, ' ');
}

export function photoSearchPath(query, { perPage = 12, orientation } = {}) {
  const params = new URLSearchParams({ query: cleanQuery(query), perPage: String(perPage) });
  if (orientation) params.set('orientation', orientation);
  return `/photos/search?${params}`;
}

// Verständliche Meldung je Fehlerart (503 = nicht eingerichtet/Pexels weg, 429 = Limit)
export function photoErrorMessage(error) {
  if (error?.status === 429) return 'Too many photo searches right now. Please try again later.';
  if (error?.status === 503) return error.message || 'Photo search is currently unavailable.';
  return error?.message || 'Photo search failed. Please try again.';
}

// Pflicht-Namensnennung laut Pexels-Richtlinien
export function photoCredit(photo) {
  const name = photo?.photographer?.trim();
  return name ? `Photo by ${name} on Pexels` : 'Photo from Pexels';
}

// Selbst gewähltes Pexels-Foto je Gericht (Meal ideas): je Nutzer im Browser gespeichert, Schlüssel ist
// der Gerichtname, damit die Wahl auch bei neuen Ideen mit demselben Gericht bleibt.
const PHOTO_FIELDS = ['id', 'alt', 'width', 'height', 'avgColor', 'small', 'medium', 'large',
  'photographer', 'photographerUrl', 'pexelsUrl'];
const MAX_MEAL_PHOTOS = 100;

export const mealPhotoKey = userId => `bebetter.mealPhotos.${userId ?? 'guest'}`;
export const dishKey = name => cleanQuery(name).toLowerCase();

function readAll(storage, userId) {
  try {
    const all = JSON.parse(storage?.getItem(mealPhotoKey(userId)) ?? '{}');
    return all && typeof all === 'object' && !Array.isArray(all) ? all : {};
  } catch {
    return {};
  }
}

export function loadMealPhoto(storage, userId, dish) {
  const photo = readAll(storage, userId)[dishKey(dish)];
  return photo && typeof photo.medium === 'string' && /^https:\/\//.test(photo.medium) ? photo : null;
}

// photo = null entfernt die eigene Wahl (dann wieder das Standardfoto der Idee)
export function saveMealPhoto(storage, userId, dish, photo) {
  const all = readAll(storage, userId);
  const key = dishKey(dish);
  delete all[key];
  const kept = photo
    ? Object.fromEntries(PHOTO_FIELDS.filter(f => photo[f] != null).map(f => [f, photo[f]]))
    : null;
  if (kept) all[key] = kept;
  const keys = Object.keys(all);
  for (const old of keys.slice(0, Math.max(0, keys.length - MAX_MEAL_PHOTOS))) delete all[old];
  try { storage?.setItem(mealPhotoKey(userId), JSON.stringify(all)); } catch { /* Speicher voll/gesperrt */ }
  return kept;
}

// Quelle eines Standardfotos aus dem Ernährungsdienst (ältere Bilder stammen noch von Pixabay)
export function imageProvider(sourceUrl) {
  return /^https:\/\/([a-z0-9-]+\.)?pixabay\.com\//i.test(sourceUrl ?? '')
    ? { name: 'Pixabay', url: 'https://pixabay.com' }
    : { name: 'Pexels', url: 'https://www.pexels.com' };
}
