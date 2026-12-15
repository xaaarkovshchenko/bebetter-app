export const loadProfile = authorized => authorized('/profile');
export const updateProfile = (authorized, body) => authorized('/profile', { method: 'PUT', body });export const loadLevelSuggestion = authorized => authorized('/profile/level-suggestion');
export const acceptLevelSuggestion = authorized =>
  authorized('/profile/level-suggestion/accept', { method: 'POST' });
export const dismissLevelSuggestion = authorized =>
  authorized('/profile/level-suggestion/dismiss', { method: 'POST' });
