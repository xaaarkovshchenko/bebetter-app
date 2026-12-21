-- V31: Support-Meldungen aus den App-Einstellungen (Problem melden / Wunsch äußern), im Admin bearbeitbar.
-- Mit dem Konto werden auch die Meldungen gelöscht; sie stehen im Datenexport.
CREATE TABLE support_meldung (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nutzer_id     BIGINT NOT NULL REFERENCES nutzer(id) ON DELETE CASCADE,
    art           VARCHAR(10) NOT NULL CHECK (art IN ('PROBLEM', 'WISH')),
    text          VARCHAR(2000) NOT NULL,
    erstellt_am   TIMESTAMP WITH TIME ZONE NOT NULL,
    erledigt_am   TIMESTAMP WITH TIME ZONE
);
CREATE INDEX support_meldung_status ON support_meldung (erledigt_am, erstellt_am DESC);
CREATE INDEX support_meldung_nutzer ON support_meldung (nutzer_id, erstellt_am DESC);
