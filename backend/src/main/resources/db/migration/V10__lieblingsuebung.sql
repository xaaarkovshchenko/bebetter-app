-- Lieblingsübungen je Nutzer. Gespeichert wird die Grundübung der Varianten-Kette
-- (z. B. knee_push_up für alle Liegestütz-Stufen), damit der Stern beim Wechsel der Variante bleibt.
CREATE TABLE lieblingsuebung (
    nutzer_id  BIGINT      NOT NULL REFERENCES nutzer (id) ON DELETE CASCADE,
    uebung_id  VARCHAR(40) NOT NULL REFERENCES uebung (id) ON DELETE CASCADE,
    erstellt_am TIMESTAMP  NOT NULL DEFAULT now(),
    PRIMARY KEY (nutzer_id, uebung_id)
);
