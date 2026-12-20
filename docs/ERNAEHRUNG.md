# Ernährung (nutrition-service)

Eigener Microservice im Ordner `nutrition-service/` (Spring Boot 3.5, Java 21, Port 8081) mit eigener
Datenbank `bebetter_nutrition` (Container `nutrition-db`, Port 5434). Das Haupt-Backend bleibt unverändert.

## Kern: Foto-Tagebuch
Der Nutzer fotografiert alles, was er isst („Snap your meal“). Der Browser verkleinert das Foto auf höchstens
1024 px, der Dienst prüft das Format (JPEG, PNG, WebP, max. 5 MB) und schickt es an die KI. Die Schätzung
(Gericht, Bestandteile mit Gramm, kcal, Makros, Sicherheit low/medium/high) wird **nicht gespeichert**: Der Nutzer
wählt die Portion (½ bis 1½) oder ändert die Zahlen, erst „Add to diary“ legt den Eintrag an. Das Foto selbst
wird nirgends gespeichert. Nur ein kleines Vorschaubild (im Browser auf 200 px verkleinert, JPEG, höchstens 40 KB)
wird mit dem Tagebucheintrag gespeichert (Spalte `vorschau`, V4) und mit ihm gelöscht. Ist kein Essen zu sehen, kommt eine Fehlermeldung. Die Tagesbilanz oben zeigt
gegessen gegen Ziel. „Meal ideas“ (Tagesplan) ist nur ein optionaler Vorschlag weiter unten.

## Ablauf
1. Beim ersten Besuch von `/nutrition` startet der Assistent selbst und stellt vorbereitete Fragen:
   einmaliger Hinweis zur Datennutzung durch Google Gemini (Free Tier) → Ernährungsform → Unverträglichkeiten →
   Abneigungen → Mahlzeiten pro Tag → Aktivität im Alltag. Ohne Zustimmung gibt es keine KI-Funktionen.
2. Alter, Größe, Gewicht, Ziel und Trainingstage liest der Dienst bei jedem Aufruf über `GET /profile` vom
   Haupt-Backend (mit dem Token des Nutzers). Er speichert davon nichts.
3. Tagesziele rechnet der Dienst selbst (`TargetCalculator`), nicht die KI:
   - Grundumsatz nach Mifflin-St Jeor (männlich +5, weiblich −161, divers −78)
   - × Aktivitätsfaktor: Alltag 1,2 / 1,375 / 1,55 + 0,05 je Trainingstag, höchstens 1,9
   - Ziel: Fettabbau −20 %, Muskelaufbau +10 %, Gesundheit ±0; nie unter Grundumsatz oder 1.200 kcal
   - Protein 2,0 / 1,8 / 1,6 g je kg (bei BMI über 27 zählt das Gewicht bei BMI 27), Fett 25 %, Rest Kohlenhydrate
4. Die KI schlägt nur Gerichte für die vorgegebenen Mahlzeit-Ziele vor. Weicht die Summe mehr als 10 % vom
   Tagesziel ab, wird die Antwort verworfen.
5. Meal ideas: jede Mahlzeit mit Uhrzeit (Frühstück 7:30, Mittag 12:30, Snack 15:30 bzw. 10:00 und 15:30,
   Abend 18:30) und einem Foto von [Openverse](https://openverse.org) (offene Suche für Creative-Commons-Bilder
   aus Flickr, Wikimedia u. a.; **kein Key nötig**). Gesucht wird nur, wenn der Nutzer Meal ideas anfordert. Das
   Openverse-Vorschaubild wird einmal geladen (nur von api.openverse.org, max. 1,5 MB), in `gericht_bild`
   gespeichert und über `GET /nutrition/images/{id}` ausgeliefert; ein Gericht kostet also nur einmal eine
   Anfrage, ohne Treffer wird 24 h nicht erneut gefragt. Namensnennung nach Lizenz: Fotograf (Link zur Quelle),
   Lizenz (Link, gespeichert seit V5) und „via Openverse“. Ältere Pixabay-Bilder bleiben und werden weiter mit
   „Pixabay“ genannt.
   Fotos kommen nur automatisch, eine eigene Fotowahl gibt es nicht. Ohne Anmeldung hat Openverse ein kleineres
   Anfrage-Limit: bei 429 wird 15 Minuten nicht gefragt (Meal ideas dann ohne Foto).
6. Tagebuch: Einträge aus Foto, manuell oder aus „Meal ideas“ („I ate this“). Foto-Einträge zeigen ihr
   Vorschaubild, Einträge aus Meal ideas das Beispielfoto der Idee (`bild_url`), sonst ein Symbol.

## KI-Schnittstelle
`NutritionAi` (austauschbar). Auswahl über `AI_PROVIDER`:
- `auto` (Standard): Gemini, wenn `GEMINI_API_KEY` gesetzt ist, dahinter Groq, wenn `GROQ_API_KEY` gesetzt ist;
  ohne Keys `fake`
- `gemini`: `GeminiNutritionAi`, REST `generateContent` mit festem JSON-Schema. `GEMINI_MODEL` ist eine
  Liste, durch Komma getrennt (Standard `gemini-flash-latest,gemini-flash-lite-latest`). Beim ersten Aufruf lädt
  der Dienst die Modellliste des Keys und hängt verfügbare Flash-Modelle an (ohne Bild-, TTS-, Audio-Modelle),
  höchstens 4. Bei 429/500/503/504 wartet er 1 s und 3 s und versucht es erneut, danach nimmt er das nächste
  Modell; ein Modell mit 404 wird übersprungen. Höchstens 50 s je Anfrage. Ein gescheiterter Versuch zählt
  nicht zum Tageslimit; der Nutzer sieht „very busy“ (Überlastung) oder „free limit reached“ (Limit).
- Ausweich-KI `groq`: `GroqNutritionAi` (OpenAI-kompatible Chat-API, JSON-Modus, gleiche Prüfung der Antwort).
  Kommt nur dran, wenn alle Gemini-Modelle nicht verfügbar sind (`FallbackNutritionAi`). Braucht ein Modell, das
  Bilder versteht: `GROQ_MODEL` (Standard `qwen/qwen3.8-27b`; die früheren Llama-4-Modelle hat Groq 2026 abgeschaltet,
  siehe console.groq.com/docs/deprecations);
  ein Modell mit 404/400 wird übersprungen. „Kein Essen auf dem Foto“ ist eine gültige Antwort und löst keinen
  Wechsel aus. Weil Fotos dann auch an Groq gehen können, nennt der Hinweis beide Anbieter (Hinweis-Version 2:
  bestehende Nutzer stimmen einmal neu zu). Hinweis-Version 3 nennt das gespeicherte Vorschaubild.
- `fake`: feste Rezepte und eine feste Demo-Fotoschätzung, ohne Internet und ohne Key

Die Antwort von Gemini wird geprüft: Zahlen werden begrenzt, kcal muss grob zu den Makros passen
(4/4/9 kcal je g, sonst zählen die Makros), ein Plan muss ±10 % zum Tagesziel passen.

Regeln für echte KI-Anbieter (`AiRules`): nur Fitness- und Ernährungsthemen, sonst keine Antwort; keine
Auskunft über andere Nutzer, App-Interna oder Sicherheit. An die KI gehen nur Ziele und Antworten des
angemeldeten Nutzers, nie Name, E-Mail oder IDs. Freitext (Abneigungen) prüft `InputGuard`: nur kurze
Lebensmittelnamen, typische Umlenkungsversuche („ignore“, „prompt“, „password“ …) werden abgelehnt.

## Tageslimits
Pro Nutzer und Tag (Europe/Berlin): `NUTRITION_PHOTOS_PER_DAY` (Standard 20) und `NUTRITION_PLANS_PER_DAY`
(Standard 5). Zusätzlich gilt ein gemeinsames Tageslimit aller Nutzer zusammen,
`NUTRITION_AI_REQUESTS_PER_DAY` (Standard 300), damit viele (Fake-)Konten das Free-Tier-Kontingent nicht
leerräumen können. Ist das Gemini-Kontingent selbst erschöpft (HTTP 429), sieht der Nutzer „try again in a few minutes“. Die Seite zeigt, wie viele Anfragen heute noch übrig sind. Scheitert eine
Anfrage, zählt sie nicht.

## Umgebungsvariablen
| Variable | Standard | Zweck |
|---|---|---|
| `JWT_SECRET` | – (Pflicht) | derselbe Wert wie im Haupt-Backend |
| `NUTRITION_DB_URL` | `jdbc:postgresql://localhost:5434/bebetter_nutrition` | eigene Datenbank |
| `BACKEND_URL` | `http://localhost:8080` | Haupt-Backend für `/profile` |
| `FRONTEND_URL` | `http://localhost:5173` | CORS |
| `AI_PROVIDER` | `auto` | KI-Anbieter (auto, gemini, groq, fake); `groq` nur zum Testen von Groq allein |
| `GEMINI_API_KEY` | – | Key aus aistudio.google.com, nur lokal setzen, nie committen |
| `GROQ_API_KEY` | – | optional, Ausweich-KI (console.groq.com, kostenlos); nur lokal bzw. als Heroku Config Var setzen, nie committen |
| `GROQ_MODEL` | `qwen/qwen3.8-27b` | Groq-Modelle mit Bildverständnis, mehrere durch Komma |
| `MEAL_IMAGES_ENABLED` | `true` | Fotos für Meal ideas von Openverse (kein Key nötig); `false` schaltet sie ab |
| `GEMINI_MODEL` | `gemini-flash-latest,gemini-flash-lite-latest` | bevorzugte Modelle, dahinter automatische Ersatzmodelle |
| `NUTRITION_PORT` | `8081` | Port des Dienstes |

### Groq-Key lokal setzen und testen
Der Dienst liest keine `.env`-Datei, wenn er mit `mvn spring-boot:run` läuft. Den Key im Terminal des
Ernährungsdienstes setzen, ohne dass er im Verlauf landet (`read -s` zeigt die Eingabe nicht an):

    read -s GROQ_API_KEY && export GROQ_API_KEY

In IntelliJ stattdessen unter *Run → Edit Configurations → Environment variables* eintragen.
Key prüfen, ohne ihn auszugeben (Antwort `200` = gültig, `401` = falscher Key):

    curl -s -o /dev/null -w '%{http_code}\n' https://api.groq.com/openai/v1/models -H "Authorization: Bearer $GROQ_API_KEY"

Groq allein in der App testen: einmal mit `AI_PROVIDER=groq` starten und ein Foto analysieren. Das Log zeigt
`AI providers in order: [groq/qwen/qwen3.8-27b]`. Danach `AI_PROVIDER` wieder weglassen (Standard `auto`).

## Endpunkte (alle mit Bearer-Token, Rolle USER)
`GET /nutrition/status` · `POST /nutrition/consent` · `PUT /nutrition/preferences` · `GET /nutrition/targets` ·
`GET /nutrition/today` (optional `?date=YYYY-MM-DD`, bis 60 Tage zurück, nur ansehen) · `PUT /nutrition/water` (`{glasses}` 0–30) · `GET /nutrition/recent` (zuletzt gegessen) · `POST /nutrition/photo` (multipart `image`, optional `grams` 10–3000 als Gesamtmenge für die KI, nur Schätzung) · `POST /nutrition/plans` · `POST /nutrition/plans/{planId}/meals/{mealId}/eaten` ·
`POST /nutrition/log` (`source` manual oder photo, optional `slot` breakfast/lunch/snack/dinner, sonst nach Uhrzeit) · `DELETE /nutrition/log/{id}` · `GET /nutrition/health` (offen) · `GET /nutrition/images/{id}` (offen, Beispielfotos)

## Seite (kompakt)
Tabs Heute | Ideen | Woche. Heute: Tagesring (kcal) mit Makro-Ringen, Wasser, Foto-Knopf mit „+“ (Kamera, Galerie, Text, Zuletzt gegessen, Wasser), Ein-Zeilen-Hinweis (regelbasiert, kein KI-Aufruf) und die Liste. Die Wochenwerte werden im Browser aus `/nutrition/history?days=7` berechnet. Migration V6: Spalte `mahlzeit` und Tabelle `wasser`.

## Abgemeldete Tokens
Der Dienst fragt beim Haupt-Backend (`GET /auth/check`), ob ein Token noch gilt (nicht abgemeldet, Konto nicht
gelöscht, Passwort seitdem nicht geändert). Gültige Antworten merkt er sich 60 Sekunden; ein abgemeldetes Token
gilt hier also höchstens noch eine Minute. Ist das Backend nicht erreichbar, lehnt der Dienst ab.
