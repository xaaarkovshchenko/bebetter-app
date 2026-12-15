-- V19: Übersetzte Ausführungsanleitungen (Gemini, einmal je Übung und Sprache, danach aus dem Cache)
CREATE TABLE uebung_anleitung_sprache (
    uebung_id  VARCHAR(40) NOT NULL REFERENCES uebung (id) ON DELETE CASCADE,
    sprache    VARCHAR(2)  NOT NULL CHECK (sprache IN ('de', 'ru', 'uk')),
    anleitung  TEXT        NOT NULL,
    erstellt   TIMESTAMP   NOT NULL DEFAULT now(),
    PRIMARY KEY (uebung_id, sprache)
);
