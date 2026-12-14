// Hilfen für die Fotosuche bei Meal ideas (Openverse über den Ernährungsdienst), ohne React testbar

export const MAX_QUERY_LENGTH = 80;

export function cleanQuery(query) {
  return String(query ?? '').trim().replace(/\s+/g, ' ');
}

// Verständliche Meldung je Fehlerart (503 = abgeschaltet/Openverse nicht erreichbar, 429 = Limit)
export function photoErrorMessage(error) {
  if (error?.status === 429) return 'Too many photo searches right now. Please try again in a minute.';
  if (error?.status === 503) return error.message || 'Photo search is currently unavailable.';
  return error?.message || 'Photo search failed. Please try again.';
}

// Selbst gewähltes Foto je Gericht: je Nutzer im Browser gespeichert. Gespeichert wird nur die Adresse
// beim Ernährungsdienst (/nutrition/images/…) samt Namensnennung und Lizenz, nie eine fremde Bildadresse.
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

const validImage = image => image && typeof image.url === 'string' && /^\/nutrition\/images\/\d+$/.test(image.url);

export function loadMealPhoto(storage, userId, dish) {
  const image = readAll(storage, userId)[dishKey(dish)];
  return validImage(image) ? image : null;
}

// image = null entfernt die eigene Wahl (dann wieder das vorgeschlagene Foto)
export function saveMealPhoto(storage, userId, dish, image) {
  const all = readAll(storage, userId);
  const key = dishKey(dish);
  delete all[key];
  const kept = validImage(image)
    ? {
      url: image.url, photographer: String(image.photographer ?? ''), sourceUrl: String(image.sourceUrl ?? ''),
      license: image.license ? String(image.license) : null, licenseUrl: image.licenseUrl ? String(image.licenseUrl) : null,
    }
    : null;
  if (kept) all[key] = kept;
  const keys = Object.keys(all);
  for (const old of keys.slice(0, Math.max(0, keys.length - MAX_MEAL_PHOTOS))) delete all[old];
  try { storage?.setItem(mealPhotoKey(userId), JSON.stringify(all)); } catch { /* Speicher voll/gesperrt */ }
  return kept;
}
