-- Sprache der App je Nutzer (Settings). NULL: noch nicht gewählt, die App folgt dann der Browsersprache.
ALTER TABLE nutzer_einstellung ADD COLUMN sprache VARCHAR(2)
    CHECK (sprache IS NULL OR sprache IN ('en', 'de', 'ru', 'uk'));
