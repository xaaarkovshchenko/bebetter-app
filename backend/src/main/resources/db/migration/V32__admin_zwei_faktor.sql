-- Zwei-Faktor-Anmeldung (TOTP) für den Adminbereich: Haupt-Admin und Sub-Admins
CREATE TABLE admin_2fa (
    nutzer_id    BIGINT PRIMARY KEY REFERENCES nutzer (id) ON DELETE CASCADE,
    secret_enc   VARCHAR(200) NOT NULL,            -- AES-GCM-verschlüsselt, nie im Klartext
    last_step    BIGINT NOT NULL DEFAULT 0,        -- zuletzt benutzter 30-s-Schritt (ein Code gilt nur einmal)
    erstellt_am  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE admin_2fa_recovery (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nutzer_id    BIGINT NOT NULL REFERENCES nutzer (id) ON DELETE CASCADE,
    code_hash    CHAR(64) NOT NULL,                -- SHA-256, der Code selbst wird nur einmal angezeigt
    benutzt_am   TIMESTAMPTZ
);
CREATE INDEX idx_admin_2fa_recovery_nutzer ON admin_2fa_recovery (nutzer_id);
