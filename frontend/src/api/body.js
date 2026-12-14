// Körpergewicht-Verlauf und Fortschrittsfotos (Profilseite, nur eigene Daten)
export const loadWeights = authorized => authorized('/body/weights');
export const logWeight = (authorized, weight) => authorized('/body/weights/today', { method: 'PUT', body: { weight } });
export const deleteWeight = (authorized, date) => authorized(`/body/weights/${date}`, { method: 'DELETE' });
export const saveGoalWeight = (authorized, goalWeight) =>
  authorized('/body/goal-weight', { method: 'PUT', body: { goalWeight } });

export const loadPhotos = authorized => authorized('/body/photos', { timeout: 20000 });
export const loadPhoto = (authorized, date) => authorized(`/body/photos/${date}`, { timeout: 20000 });
export const savePhoto = (authorized, body) =>
  authorized('/body/photos/today', { method: 'PUT', body, timeout: 30000 });
export const deletePhoto = (authorized, date) => authorized(`/body/photos/${date}`, { method: 'DELETE' });
