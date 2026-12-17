-- V27: Telegram-Bot. Ein Konto kann mit genau einem Telegram-Chat verknüpft werden (und umgekehrt).
-- erinnerung_stunde: volle Stunde (Europe/Berlin) für die Trainings-Erinnerung, NULL = aus.
-- letzte_erinnerung: Tag der letzten Erinnerung, damit pro Tag höchstens eine kommt.
-- Wird mit dem Konto gelöscht.
CREATE TABLE telegram_verknuepfung (
    nutzer_id          BIGINT       PRIMARY KEY REFERENCES nutzer(id) ON DELETE CASCADE,
    chat_id            BIGINT       NOT NULL UNIQUE,
    sprache            VARCHAR(5)   NOT NULL DEFAULT 'en',
    erinnerung_stunde  SMALLINT     CHECK (erinnerung_stunde BETWEEN 0 AND 23),
    letzte_erinnerung  DATE,
    verbunden_am       TIMESTAMP WITH TIME ZONE NOT NULL
);

-- Einmal-Codes für den Link t.me/<bot>?start=<code> (15 Minuten gültig).
-- Gespeichert wird nur der SHA-256-Hash, nicht der Code selbst.
CREATE TABLE telegram_code (
    code_hash    CHAR(64)     PRIMARY KEY,
    nutzer_id    BIGINT       NOT NULL REFERENCES nutzer(id) ON DELETE CASCADE,
    gueltig_bis  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX telegram_code_nutzer ON telegram_code (nutzer_id);
