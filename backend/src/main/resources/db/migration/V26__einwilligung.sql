-- V26: Zustimmungen bei der Registrierung (Nachweis nach Art. 7 Abs. 1 DSGVO).
-- art: NUTZUNG_DATENSCHUTZ = Nutzungsbedingungen akzeptiert und Datenschutzerklärung gelesen,
--      GESUNDHEITSDATEN    = ausdrückliche Einwilligung in Körper- und Gesundheitsdaten (Art. 9 Abs. 2 lit. a DSGVO).
-- version: Fassung des Textes (backend LegalConsents.VERSION), damit eine neue Fassung neu abgefragt werden kann.
-- Wird mit dem Konto gelöscht.
CREATE TABLE nutzer_einwilligung (
    nutzer_id      BIGINT       NOT NULL REFERENCES nutzer(id) ON DELETE CASCADE,
    art            VARCHAR(30)  NOT NULL CHECK (art IN ('NUTZUNG_DATENSCHUTZ', 'GESUNDHEITSDATEN')),
    version        INTEGER      NOT NULL CHECK (version >= 1),
    zugestimmt_am  TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (nutzer_id, art)
);
