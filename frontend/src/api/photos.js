import { photoSearchPath } from '../utils/photos.js';

// Bildersuche über das Backend (Pexels). Nur auf Nutzeraktion aufrufen, nie automatisch.
export const searchPhotos = (authorized, query, options = {}) =>
  authorized(photoSearchPath(query, options), { timeout: 15000 });
