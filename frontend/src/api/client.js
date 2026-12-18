import { ApiError, apiResponse } from '../utils/apiResponse.js';
import { language } from '../utils/locale.js';
import { translateExerciseNames } from '../i18n/index.js';
// KI-Log Nr. 9, 11, 13, 19
export { ApiError };
export const API_URL = (import.meta.env.VITE_API_URL || '').replace(/\/$/, '');
// Ernährungsdienst: lokal und mit Caddy unter derselben Adresse wie die API (/nutrition/*);
// ohne gemeinsamen Proxy (z. B. Heroku) hat er eine eigene Adresse (VITE_NUTRITION_URL).
export const NUTRITION_URL = (import.meta.env.VITE_NUTRITION_URL || '').replace(/\/$/, '');
export const baseUrl = path => (NUTRITION_URL && path.startsWith('/nutrition') ? NUTRITION_URL : API_URL);
// Bild-Adressen des Ernährungsdienstes (z. B. /nutrition/images/12) sind relativ. Mit eigener Adresse des
// Dienstes (Heroku) muss <img> sie dort laden, nicht beim Frontend; data:-Bilder bleiben, wie sie sind.
export const assetUrl = url => (typeof url === 'string' && url.startsWith('/nutrition/') ? `${baseUrl(url)}${url}` : url);
const DEFAULT_TIMEOUT = 8000; // Kontoanfragen: 8 s; Plananfragen übergeben 60 s

export async function request(path, { method = 'GET', body, token, timeout = DEFAULT_TIMEOUT, list = false } = {}) {
  let response;
  // FormData (z. B. Foto-Upload) schickt der Browser selbst als multipart, ohne JSON
  const form = typeof FormData !== 'undefined' && body instanceof FormData;
  try {
    response = await fetch(`${baseUrl(path)}${path}`, {
      method,
      headers: {
        Accept: 'application/json',
        'Accept-Language': language(),   // Sprache der App (z. B. für KI-Texte im Ernährungsdienst)
        ...(body !== undefined && !form ? { 'Content-Type': 'application/json' } : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      ...(body !== undefined ? { body: form ? body : JSON.stringify(body) } : {}),
      signal: AbortSignal.timeout(timeout),
    });
  } catch (e) {
    if (e?.name === 'TimeoutError')
      throw new ApiError('The server took too long to respond. Please try again.', 0, null);
    throw new ApiError('Backend not reachable. Please try again.', 0, null);
  }
  return translateExerciseNames(apiResponse(await response.text(), response.status, response.ok, list));
}

export function getHealth() {
  return request('/health');
}