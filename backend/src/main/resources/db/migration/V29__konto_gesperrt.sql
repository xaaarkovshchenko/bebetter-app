-- V29: Konto sperren (Admin-Bereich). gesperrt_am = NULL: normal. Gesperrte Konten können sich nicht anmelden;
-- beim Sperren werden alle Tokens ungültig gemacht (token_version) und die Telegram-Verknüpfung entfernt.
ALTER TABLE nutzer ADD COLUMN gesperrt_am TIMESTAMP WITH TIME ZONE;
