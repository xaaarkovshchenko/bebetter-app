-- V6: Mahlzeit-Zuordnung je Tagebucheintrag (Frühstück, Mittag, Snack, Abend) und Wasser-Zähler je Tag.
ALTER TABLE mahlzeit_eintrag ADD COLUMN mahlzeit VARCHAR(10);

CREATE TABLE wasser (
    nutzer_id BIGINT NOT NULL,
    datum     DATE NOT NULL,
    glaeser   INTEGER NOT NULL CHECK (glaeser BETWEEN 0 AND 30),
    PRIMARY KEY (nutzer_id, datum)
);
