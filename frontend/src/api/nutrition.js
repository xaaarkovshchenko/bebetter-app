// Ernährungsdienst (eigener Microservice, lokal über den Vite-Proxy /nutrition → Port 8081)
export const loadNutritionStatus = authorized => authorized('/nutrition/status');
export const giveAiConsent = authorized => authorized('/nutrition/consent', { method: 'POST' });
export const savePreferences = (authorized, body) => authorized('/nutrition/preferences', { method: 'PUT', body });
// date (yyyy-mm-dd) = früherer Tag, nur zum Ansehen
export const loadToday = (authorized, date) => authorized(date ? `/nutrition/today?date=${date}` : '/nutrition/today');
export const setWater = (authorized, glasses) => authorized('/nutrition/water', { method: 'PUT', body: { glasses } });
// Zuletzt gegessen: je Gericht der neueste Eintrag
export const loadRecent = authorized => authorized('/nutrition/recent', { list: true });
// Kalorien und Makros je Tag (Startseite)
export const loadNutritionHistory = (authorized, days = 7) =>
  authorized(`/nutrition/history?days=${days}`, { list: true });
// Ein Plan kann bei einer echten KI einige Sekunden dauern
export const createPlan = authorized => authorized('/nutrition/plans', { method: 'POST', timeout: 90000 });
export const markEaten = (authorized, planId, mealId) =>
  authorized(`/nutrition/plans/${planId}/meals/${mealId}/eaten`, { method: 'POST' });
export const addLogEntry = (authorized, body) => authorized('/nutrition/log', { method: 'POST', body });
export const deleteLogEntry = (authorized, id) => authorized(`/nutrition/log/${id}`, { method: 'DELETE' });
// Foto als multipart; die KI braucht je nach Bild einige Sekunden. grams = optionale Menge des Gerichts
export function estimatePhoto(authorized, blob, grams) {
  const body = new FormData();
  body.append('image', blob, 'meal.jpg');
  if (grams) body.append('grams', String(grams));
  return authorized('/nutrition/photo', { method: 'POST', body, timeout: 90000 });
}
// Settings-Seite: Zustimmung zurücknehmen, Export und Löschen der Ernährungsdaten
export const withdrawAiConsent = authorized => authorized('/nutrition/consent', { method: 'DELETE' });
export const exportNutrition = authorized => authorized('/nutrition/export', { timeout: 30000 });
export const deleteNutritionData = authorized => authorized('/nutrition/account', { method: 'DELETE' });
