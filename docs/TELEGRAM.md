# Telegram-Bot

Der Bot läuft im Backend (Paket `de.bebetter.backend.telegram`) und holt Nachrichten per
Long Polling ab. Er braucht deshalb keine eigene öffentliche Adresse und keinen Webhook.
Wichtig: Mit demselben Token darf nur **eine** Backend-Instanz laufen.

## Was der Bot kann

| Eingabe | Antwort |
|---|---|
| `/start <code>` (über den Link aus der App) | verknüpft den Chat mit dem Konto |
| `/today` | heutiges Training mit Übungen, Sätzen, Wiederholungen, Gewicht |
| `/week` | Einheiten dieser Woche und wie viele erledigt sind |
| `/reminder 18`, `/reminder off` | tägliche Erinnerung an Trainingstagen um 18:00 (Standard) bzw. aus |
| Foto einer Mahlzeit | Kalorien- und Makro-Schätzung über den Ernährungsdienst, Knöpfe „Eintragen“ / „Verwerfen“ |
| `/language` | Sprachwahl als Tasten (EN/DE/RU/UK), gilt auch für die App |
| `/stop` | trennt den Chat vom Konto |

**Menü-Tasten unten im Chat** (Heute, Woche, Essen-Foto, Hilfe): erscheinen nach dem Verbinden, bei /start und /menu. Tippen schickt den Tastentext, der Bot behandelt ihn wie den Befehl. Jede normale Antwort ohne Inline-Knöpfe trägt die Tasten wieder mit, damit sie nicht verschwinden.

**Knöpfe:** Der Menü-Knopf links neben dem Eingabefeld und „Training öffnen“ unter /today, /week
und /help öffnen die Website direkt in Telegram (nur wenn `FRONTEND_URL` mit
`https://` beginnt; Telegram verlangt https). Man meldet sich dort einmal normal an. Unter /today steht
außerdem „Diese Woche“. Zu jeder Übung von /today schickt der Bot das GIF aus dem Katalog
(höchstens 8), mit Name, Sätzen, Wiederholungen und Gewicht.

**Texte** nutzen Telegram-HTML (fett, kursiv, Symbole); dynamische Inhalte werden mit `esc()` maskiert.

**Foto:** Als Bildunterschrift geht eine Menge („250“ oder „250 g“), die der Ernährungsdienst nutzt.
Unter dem Ergebnis stellen ½ / 1× / 1½ die Portion um, bevor man „Eintragen“ drückt. Passt das nicht, fragt „Gramm angeben“ nach der Menge (nächste Nachricht, z. B. 400) und schätzt das Foto neu.

**Wochenbericht:** Sonntag 19:00 (Europe/Berlin) an alle, deren Erinnerung nicht aus ist: Einheiten dieser
Woche und Streak (`telegram.report-cron`, `-` schaltet ihn aus).

**Sprache:** Texte in EN, DE, RU, UK, siehe `TelegramTexts`. Es gilt die im Konto gewählte Sprache
(`nutzer_einstellung.sprache`, dieselbe wie in der App); ist keine gewählt, die Sprache von Telegram
(`language_code`), bei anderen Sprachen Englisch. Beim Verbinden und mit `/language` zeigt der Bot vier Tasten
zur Sprachwahl; die Wahl wird im Konto gespeichert und gilt dann für alle Nachrichten, Erinnerungen,
den Wochenbericht und die App. Eine Änderung in den App-Settings gilt sofort auch im Bot.
Nur private Chats; in Gruppen antwortet der Bot nicht.

## Verknüpfen

1. Einstellungen → Telegram → „Mit Telegram verbinden“: `POST /account/telegram/link` erzeugt einen
   Einmal-Code (15 Minuten gültig, in der Datenbank nur als SHA-256-Hash) und den Link
   `https://t.me/<bot>?start=<code>`.
2. In Telegram auf „Starten“ tippen: der Bot löst den Code ein. Die Einstellungsseite fragt alle
   3 Sekunden `GET /account/telegram` ab und zeigt dann „Verbunden“.
3. Erinnerungszeit: `PUT /account/telegram/reminder {"hour": 7}` (null = aus), trennen:
   `DELETE /account/telegram`.

Ein Konto hat höchstens einen Chat und umgekehrt. Beim Löschen des Kontos verschwindet die
Verknüpfung (Kaskade); der Datenexport enthält sie unter `telegram`.

## Fotos

Der Bot lädt das Foto bei Telegram, erzeugt für den verknüpften Nutzer ein normales Login-Token und
ruft damit `POST /nutrition/photo` auf. KI-Einwilligung, Tageslimits und Fehlermeldungen kommen also
vom Ernährungsdienst wie in der App. Die Schätzung wartet 30 Minuten im Speicher auf „Eintragen“
(`POST /nutrition/log`, Quelle `photo`).

## Erinnerungen

`TelegramReminderJob` läuft jede volle Stunde (Europe/Berlin). Wer zu dieser Stunde eine Erinnerung
eingestellt hat und heute eine offene oder begonnene Einheit hat, bekommt eine Nachricht; höchstens
eine pro Tag.

## Einrichten

1. In Telegram @BotFather öffnen, `/newbot`, Namen und Benutzernamen wählen (muss auf `bot` enden).
2. Token und Benutzernamen in `deploy/.env` eintragen:

       TELEGRAM_BOT_TOKEN=123456:ABC...
       TELEGRAM_BOT_USERNAME=BeBetterAppBot

3. Backend neu starten: `docker compose -f docker-compose.prod.yml up -d backend`.
   Im Log steht `Telegram bot @... started`.

Lokal geht es genauso (Variablen in der Run-Konfiguration). Ohne Token ist der Bot aus und der
Bereich in den Einstellungen unsichtbar. `TELEGRAM_POLLING=false` schaltet nur das Abholen ab.

Das Token ist ein Geheimnis: nie committen. Gerät es nach außen, bei @BotFather `/revoke`.

## Datenschutz

Telegram erhält die Nachrichten des Bots (z. B. Übungen des Tages) und die geschickten Fotos.
Die Datenschutzerklärung (`frontend/src/legal/content.js`) muss Telegram als Empfänger nennen,
bevor der Bot öffentlich genutzt wird.
