-- V1: eigene Datenbank des Ernährungsdienstes.
-- nutzer_id ist die ID aus dem JWT des Haupt-Backends (kein Fremdschlüssel über Dienstgrenzen).

-- Einmalige Zustimmung zum Hinweis, dass der KI-Anbieter (Gemini Free Tier) Eingaben
-- zur Verbesserung seiner Produkte nutzen darf.
CREATE TABLE ki_einwilligung (
    nutzer_id     BIGINT PRIMARY KEY,
    version       INTEGER NOT NULL,
    zugestimmt_am TIMESTAMP WITH TIME ZONE NOT NULL
);

-- Ernährungsvorlieben, die im Trainingsprofil fehlen
CREATE TABLE ernaehrungsprofil (
    nutzer_id          BIGINT PRIMARY KEY,
    ernaehrungsform    VARCHAR(15) NOT NULL,
    unvertraeglichkeiten VARCHAR(200) NOT NULL DEFAULT '',
    abneigungen        VARCHAR(200) NOT NULL DEFAULT '',
    mahlzeiten_pro_tag INTEGER NOT NULL CHECK (mahlzeiten_pro_tag BETWEEN 3 AND 5),
    alltagsaktivitaet  VARCHAR(15) NOT NULL,
    aktualisiert_am    TIMESTAMP WITH TIME ZONE NOT NULL
);

-- Ein Ernährungsplan pro Erstellung, mit den berechneten Tageszielen
CREATE TABLE ernaehrungsplan (
    id              BIGSERIAL PRIMARY KEY,
    nutzer_id       BIGINT NOT NULL,
    datum           DATE NOT NULL,
    kcal_ziel       INTEGER NOT NULL,
    protein_g       INTEGER NOT NULL,
    kohlenhydrate_g INTEGER NOT NULL,
    fett_g          INTEGER NOT NULL,
    modell          VARCHAR(60) NOT NULL,
    erstellt_am     TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_ernaehrungsplan_nutzer_datum ON ernaehrungsplan (nutzer_id, datum);

CREATE TABLE plan_mahlzeit (
    id              BIGSERIAL PRIMARY KEY,
    plan_id         BIGINT NOT NULL REFERENCES ernaehrungsplan(id) ON DELETE CASCADE,
    position        INTEGER NOT NULL,
    slot            VARCHAR(15) NOT NULL,
    name            VARCHAR(120) NOT NULL,
    zutaten         TEXT NOT NULL,
    zubereitung     TEXT NOT NULL,
    kcal            INTEGER NOT NULL,
    protein_g       INTEGER NOT NULL,
    kohlenhydrate_g INTEGER NOT NULL,
    fett_g          INTEGER NOT NULL
);

-- Ernährungstagebuch: was wirklich gegessen wurde
CREATE TABLE mahlzeit_eintrag (
    id              BIGSERIAL PRIMARY KEY,
    nutzer_id       BIGINT NOT NULL,
    datum           DATE NOT NULL,
    quelle          VARCHAR(10) NOT NULL,
    beschreibung    VARCHAR(120) NOT NULL,
    kcal            INTEGER NOT NULL CHECK (kcal BETWEEN 0 AND 5000),
    protein_g       INTEGER NOT NULL CHECK (protein_g BETWEEN 0 AND 500),
    kohlenhydrate_g INTEGER NOT NULL CHECK (kohlenhydrate_g BETWEEN 0 AND 1000),
    fett_g          INTEGER NOT NULL CHECK (fett_g BETWEEN 0 AND 500),
    ki_sicherheit   VARCHAR(10),
    erstellt_am     TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_mahlzeit_eintrag_nutzer_datum ON mahlzeit_eintrag (nutzer_id, datum);

-- Zähler für die Tageslimits der KI-Anfragen
CREATE TABLE ki_nutzung (
    nutzer_id BIGINT NOT NULL,
    datum     DATE NOT NULL,
    art       VARCHAR(10) NOT NULL,
    anzahl    INTEGER NOT NULL,
    PRIMARY KEY (nutzer_id, datum, art)
);
