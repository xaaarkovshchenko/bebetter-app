-- V28: Sub-Admins und Aktionsprotokoll des Adminbereichs.
-- admin_berechtigung: dieses (normale) Konto darf zusätzlich den Adminbereich nutzen (Sub-Admin).
--   Wird mit dem Konto gelöscht; erteilt_von bleibt leer, wenn der Haupt-Admin nicht mehr existiert.
-- admin_protokoll: wer hat wann was getan. Das Ziel wird nur als Konto-Nummer gespeichert (keine E-Mail),
--   damit nach dem Löschen eines Kontos keine personenbezogenen Daten im Protokoll bleiben.
CREATE TABLE admin_berechtigung (
    nutzer_id    BIGINT PRIMARY KEY REFERENCES nutzer(id) ON DELETE CASCADE,
    erteilt_von  BIGINT REFERENCES nutzer(id) ON DELETE SET NULL,
    erteilt_am   TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE admin_protokoll (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    zeitpunkt    TIMESTAMP WITH TIME ZONE NOT NULL,
    akteur_id    BIGINT REFERENCES nutzer(id) ON DELETE SET NULL,
    akteur_name  VARCHAR(100) NOT NULL,
    aktion       VARCHAR(40)  NOT NULL,
    ziel_id      BIGINT
);
CREATE INDEX admin_protokoll_zeit ON admin_protokoll (zeitpunkt DESC, id DESC);
