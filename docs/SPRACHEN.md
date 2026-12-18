# Sprachen (Mehrsprachigkeit)

Die App gibt es auf Englisch (Basis), Deutsch, Russisch und Ukrainisch.

## Wie es funktioniert

- Bibliothek: [react-i18next](https://react.i18next.com/) mit i18next, eingerichtet in `frontend/src/i18n/index.js`.
- Texte: eine JSON-Datei je Sprache und Bereich in `frontend/src/i18n/locales/<sprache>/<bereich>.json`
  (z. B. `de/profile.json`). Fehlt ein Text, erscheint der englische.
- Sprache wählen: in **Settings → Sprache**. Sie wird im Konto gespeichert (`nutzer_einstellung.sprache`, V18)
  und gilt auf jedem Gerät und im Telegram-Bot. Vor dem Login: Umschalter über dem Formular; diese Wahl wird nach
  dem Login ins Konto übernommen.
- Ohne eigene Wahl (Reihenfolge in `initialLanguage`, `utils/locale.js`): 1. zuletzt gewählte Sprache (localStorage
  `bebetter.language`), 2. Telegram-Sprache, wenn die Seite über einen Knopf im Bot geöffnet wurde
  (`#tgWebAppData` in der Adresse, `telegramLanguage`), 3. Sprache des Geräts/Browsers, 4. Englisch.
- Pluralformen: Englisch/Deutsch `_one`, `_other`; Russisch/Ukrainisch zusätzlich `_few`, `_many`
  (1 тренировка, 2 тренировки, 5 тренировок).
- Zahlen, Daten und Einheiten: `frontend/src/utils/locale.js` (`formatNumber`, `formatDate`, `unitLabel`),
  z. B. „1.234,5 kg“ auf Deutsch, „79,3 кг“ auf Russisch.
- Meldungen vom Server und aus der Eingabeprüfung bleiben im Code englisch (die Logik vergleicht sie).
  Beim Anzeigen übersetzt `tMessage()` sie mit `locales/<sprache>/messages.json`; der englische Satz ist der Schlüssel.
- Das Frontend schickt die Sprache als `Accept-Language` mit (für spätere KI-Texte im Ernährungsdienst).

## Neuen Text hinzufügen

1. Schlüssel in `locales/en/<bereich>.json` anlegen und im Code `t('schlüssel')` nutzen.
2. Denselben Schlüssel in `de`, `ru` und `uk` übersetzen.
3. `npm test` prüft, dass alle Sprachen dieselben Schlüssel, alle Pluralformen und dieselben Platzhalter haben.

## Stand

- Schritt 1 (fertig): Navigation, Login, Registrierung, Onboarding, Profil, Album, Settings.
- Schritt 2 (fertig): Training, Session, Übung, Katalog, Rekorde, Startseite (Bereiche `training`, `home`, `records`, `catalog`).
- Schritt 3 (fertig): Ernährungsseite, Assistent, Foto-Erfassung (Bereich `nutrition`) und KI-Texte, siehe unten.
- Schritt 4 (fertig): Übungsnamen und Anleitungen, siehe unten.

## Übungsnamen und Anleitungen

- **Namen:** Die 160 Übungen des eigenen Katalogs haben feste Übersetzungen in `locales/<sprache>/exercises.json` (Schlüssel = Übungs-ID, z. B. `pull_up`). Der API-Client (`translateExerciseNames` in `i18n/index.js`) setzt in jeder Antwort bei Objekten mit `exerciseId` und `name` den Namen der aktuellen Sprache ein; der englische Name bleibt als `nameEn` für die Suche. Wird die Sprache gewechselt, lädt der Plan neu. Neue Übung im Katalog: Eintrag in allen vier `exercises.json` ergänzen (der Test `translations.test.js` prüft das).
- **Anleitungen:** ExerciseDB liefert nur Englisch. `InstructionTranslator` (Backend) übersetzt die Schritte einer Übung beim ersten Abruf in der Sprache der Anfrage (Header `Accept-Language`) mit Gemini und speichert sie in `uebung_anleitung_sprache` (V19). Bis dahin erscheint die englische Anleitung, beim nächsten Laden die Übersetzung. Ohne `GEMINI_API_KEY` **im Backend** (nicht nur im Ernährungsdienst) bleibt es still bei Englisch; auf Heroku also `heroku config:set -a <Backend-App> GEMINI_API_KEY=...`. Einstellungen: `GEMINI_API_KEY`, `GEMINI_MODEL` (Standard `gemini-flash-lite-latest,gemini-flash-latest`: die Modelle werden der Reihe nach probiert). Eine Antwort gilt nur, wenn sie genau so viele Schritte hat wie das Original; Übersetzungen laufen nacheinander (Pause zwischen den Anfragen wegen des Free Tiers). Scheitert eine (Timeout, Limit), wird sie nach 10 Minuten erneut versucht.

## Ernährung und KI-Texte

- Die Oberfläche der Ernährungsseite steht im Bereich `nutrition`. Fehlermeldungen des Ernährungsdienstes bleiben im Code englisch und werden beim Anzeigen mit `tMessage` übersetzt; Meldungen mit Zahlen oder Mahlzeitnamen (z. B. "You have used all 5 meal idea sets ...") erkennt `tMessage` über Muster (`TEMPLATES` in `i18n/index.js`).
- Der Ernährungsdienst liest den Header `Accept-Language` (`AiLanguage`). Gemini und Groq bekommen die Anweisung, Gerichtnamen, Zutaten, Zubereitung, Foto-Gericht und Hinweis in dieser Sprache zu schreiben. Für die Fotosuche liefert die KI zusätzlich den englischen Gerichtnamen (`englishName`, wird nicht gespeichert), denn Openverse findet englische Begriffe besser.
- Gespeicherte Pläne und Tagebucheinträge behalten die Sprache, in der sie erstellt wurden. Der Demo-Modus ohne KI-Schlüssel (`FakeNutritionAi`) bleibt englisch.
- Die Schutzliste gegen Anweisungen in "Abneigungen" (`BLOCKED`) enthält nur englische Wörter; wegen der Buchstaben-Regel und der Länge von 30 Zeichen bleibt das Feld in allen Sprachen auf Lebensmittelnamen begrenzt.
