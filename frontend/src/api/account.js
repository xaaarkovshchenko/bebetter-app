// Konto, Einstellungen und Avatar (Profil- und Settings-Seite)
export const loadAccount = authorized => authorized('/account');
export const updateAccount = (authorized, body) => authorized('/account', { method: 'PUT', body });
export const changePassword = (authorized, body) => authorized('/account/password', { method: 'PUT', body });
export const updateSettings = (authorized, body) => authorized('/account/settings', { method: 'PUT', body });
export const updateAvatar = (authorized, body) => authorized('/account/avatar', { method: 'PUT', body });
export const exportAccount = authorized => authorized('/account/export', { timeout: 30000 });
export const checkPassword = (authorized, password) =>
  authorized('/account/password-check', { method: 'POST', body: { password } });
export const deleteAccount = (authorized, password) =>
  authorized('/account', { method: 'DELETE', body: { password } });

// „Training in numbers“: Kennzahlen seit der Registrierung
export const loadTrainingSummary = authorized => authorized('/records/summary');
export const saveConsents = (authorized, body) => authorized('/account/consents', { method: 'POST', body });

// Telegram-Bot: Status, Einmal-Link zum Verbinden, Erinnerungszeit, Trennen
export const loadTelegram = authorized => authorized('/account/telegram');
export const createTelegramLink = authorized => authorized('/account/telegram/link', { method: 'POST' });
export const setTelegramReminder = (authorized, hour) =>
  authorized('/account/telegram/reminder', { method: 'PUT', body: { hour } });
export const disconnectTelegram = authorized => authorized('/account/telegram', { method: 'DELETE' });

// Sub-Admins: Einmal-Token, mit dem sich der Adminbereich öffnet (verbraucht das App-Token nicht)
export const createAdminToken = authorized => authorized('/account/admin-token', { method: 'POST' });

// Support: Problem melden oder Wunsch äußern (landet im Adminbereich)
export const sendSupport = (authorized, body) => authorized('/account/support', { method: 'POST', body });
