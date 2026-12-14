// Ernährungsdienst (eigener Microservice, lokal über den Vite-Proxy /nutrition → Port 8081)
export const loadNutritionStatus = authorized => authorized('/nutrition/status');
export const giveAiConsent = authorized => authorized('/nutrition/consent', { method: 'POST' });
export const savePreferences = (authorized, body) => authorized('/nutrition/preferences', { method: 'PUT', body });
export const loadToday = authorized => authorized('/nutrition/today');
// Kalorien und Makros je Tag (Startseite)
export const loadNutritionHistory = (authorized, days = 7) =>
  authorized(`/nutrition/history?days=${days}`, { list: true });
// Ein Plan kann bei einer echten KI einige Sekunden dauern
export const createPlan = authorized => authorized('/nutrition/plans', { method: 'POST', timeout: 90000 });
export const markEaten = (authorized, planId, mealId) =>
  authorized(`/nutrition/plans/${planId}/meals/${mealId}/eaten`, { method: 'POST' });
export const addLogEntry = (authorized, body) => authorized('/nutrition/log', { method: 'POST', body });
export const deleteLogEntry = (authorized, id) => authorized(`/nutrition/log/${id}`, { method: 'DELETE' });
// Foto als multipart; die KI braucht je nach Bild einige Sekunden
export function estimatePhoto(authorized, blob) {
  const body = new FormData();
  body.append('image', blob, 'meal.jpg');
  return authorized('/nutrition/photo', { method: 'POST', body, timeout: 90000 });
}
// Eigene Fotosuche (Openverse) für „Change photo“; nur auf Knopfdruck
export const searchMealPhotos = (authorized, query) =>
  authorized(`/nutrition/photo-search?query=${encodeURIComponent(query)}`, { list: true, timeout: 15000 });
// Übernimmt einen Treffer: der Dienst lädt und speichert das Bild und liefert es selbst aus
export const chooseMealPhoto = (authorized, id) =>
  authorized('/nutrition/photo-choice', { method: 'POST', body: { id }, timeout: 20000 });
