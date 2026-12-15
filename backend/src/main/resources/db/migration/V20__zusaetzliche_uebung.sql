-- Vom Nutzer selbst zu einer Einheit hinzugefügte Übung (Plus-Knopf auf der Einheitsseite).
-- Nur diese Übungen dürfen wieder entfernt werden, solange kein Ergebnis eingetragen ist.
ALTER TABLE plan_uebung ADD COLUMN zusaetzlich BOOLEAN NOT NULL DEFAULT FALSE;
