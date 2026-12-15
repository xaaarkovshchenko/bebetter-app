-- Abmelden wirkt dauerhaft und überall:
-- token_version steht in jedem Login-Token; wird sie erhöht (z. B. Passwort geändert),
-- sind alle älteren Tokens dieses Nutzers ungültig, auf allen Geräten.
ALTER TABLE nutzer ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;

-- Gesperrte Token-IDs nach dem Abmelden, bis zu ihrem Ablauf (vorher nur im Arbeitsspeicher,
-- nach einem Neustart wären abgemeldete Tokens wieder gültig gewesen).
CREATE TABLE token_sperre (
    token_id VARCHAR(64) PRIMARY KEY,
    ablauf   TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_token_sperre_ablauf ON token_sperre (ablauf);
