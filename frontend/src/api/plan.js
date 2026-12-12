// KI-Log Nr. 13
export const loadPlan = authorized => authorized('/plans/current', { timeout: 30000 });
export const createPlan = authorized => authorized('/plans', { method: 'POST', timeout: 30000 });

export const loadAlternatives = (authorized, planExerciseId) =>
  authorized(`/plans/exercises/${planExerciseId}/alternatives`, { list: true });
export const swapExercise = (authorized, planExerciseId, exerciseId) =>
  authorized(`/plans/exercises/${planExerciseId}/swap`, { method: 'POST', body: { exerciseId } });

export const loadRecords = authorized => authorized('/records', { list: true });

export const simulateNextWeek = authorized =>
  authorized('/simulation/next-week', { method: 'POST', timeout: 30000 });
export const resetSimulation = authorized =>
  authorized('/simulation/reset', { method: 'POST', timeout: 30000 });

export const addFavorite = (authorized, exerciseId) =>
  authorized(`/favorites/${encodeURIComponent(exerciseId)}`, { method: 'PUT' });
export const removeFavorite = (authorized, exerciseId) =>
  authorized(`/favorites/${encodeURIComponent(exerciseId)}`, { method: 'DELETE' });

export const loadCatalog = authorized => authorized('/catalog', { list: true, timeout: 30000 });
export const putIntoToday = (authorized, exerciseId) =>
  authorized(`/catalog/${encodeURIComponent(exerciseId)}/use-today`, { method: 'POST', timeout: 30000 });

// Verlauf für die Startseite: Trainings je Woche, Serie, Kraftverlauf
export const loadProgress = (authorized, weeks = 12) => authorized(`/records/progress?weeks=${weeks}`);
