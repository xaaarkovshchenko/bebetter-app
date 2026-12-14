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

// Motivationsbild der Startseite: je Nutzer im Browser gespeichert (nur die Felder fürs Anzeigen
// samt Namensnennung). Kein Server-Aufruf beim Öffnen der Startseite.
const PHOTO_FIELDS = ['id', 'alt', 'width', 'height', 'avgColor', 'small', 'medium', 'large',
  'photographer', 'photographerUrl', 'pexelsUrl'];

export const motivationKey = userId => `bebetter.motivationPhoto.${userId ?? 'guest'}`;

export function loadMotivationPhoto(storage, userId) {
  try {
    const photo = JSON.parse(storage?.getItem(motivationKey(userId)) ?? 'null');
    return photo && typeof photo.medium === 'string' && /^https:\/\//.test(photo.large || photo.medium) ? photo : null;
  } catch {
    return null;
  }
}

export function saveMotivationPhoto(storage, userId, photo) {
  try {
    if (!photo) { storage?.removeItem(motivationKey(userId)); return null; }
    const kept = Object.fromEntries(PHOTO_FIELDS.filter(f => photo[f] != null).map(f => [f, photo[f]]));
    storage?.setItem(motivationKey(userId), JSON.stringify(kept));
    return kept;
  } catch {
    return photo ?? null; // Speicher voll/gesperrt: Bild gilt nur bis zum Neuladen
  }
}
