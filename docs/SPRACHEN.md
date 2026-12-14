# Sprachen (Mehrsprachigkeit)

Die App gibt es auf Englisch (Basis), Deutsch, Russisch und Ukrainisch.

## Wie es funktioniert

- Bibliothek: [react-i18next](https://react.i18next.com/) mit i18next, eingerichtet in `frontend/src/i18n/index.js`.
- Texte: eine JSON-Datei je Sprache und Bereich in `frontend/src/i18n/locales/<sprache>/<bereich>.json`
  (z. B. `de/profile.json`). Fehlt ein Text, erscheint der englische.
- Sprache wählen: in **Settings → Sprache**. Sie wird im Konto gespeichert (`nutzer_einstellung.sprache`, V18)
  und gilt auf jedem Gerät. Vor dem Login: Umschalter über dem Formular, sonst die Browsersprache.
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
- Schritt 2: Training, Bestleistungen, Startseite. Schritt 3: Ernährung (inkl. KI-Texte). Schritt 4: Übungsnamen.
