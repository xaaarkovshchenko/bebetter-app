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
   Abend 18:30) und, wenn `PEXELS_API_KEY` gesetzt ist, einem Beispielfoto von Pexels mit Nennung von Fotograf und
   Pexels. Gesucht wird nur, wenn der Nutzer Meal ideas anfordert. Jedes Bild wird einmal geladen (nur von
   images.pexels.com, max. 1,5 MB), in der Tabelle `gericht_bild` gespeichert und über `GET /nutrition/images/{id}`
   ausgeliefert. Ein Gericht kostet also nur einmal eine Pexels-Anfrage; ohne Treffer wird 24 h nicht erneut gefragt,
   bei 429 oder `X-Ratelimit-Remaining: 0` bis zum Reset (mindestens 15 min) gar nicht. Ohne Key gibt es keine
   Bilder. Früher gespeicherte Pixabay-Bilder bleiben und werden weiter mit „Pixabay“ genannt.
   Mit „Change photo“ wählt der Nutzer über die Pexels-Suche des Backends (`GET /photos/search`) ein eigenes Foto
   je Gericht; die Wahl bleibt im Browser (localStorage, je Nutzer und Gerichtname), „Use suggested photo“ setzt
   sie zurück.
6. Tagebuch: Einträge aus Foto, manuell oder aus „Meal ideas“ („I ate this“). Foto-Einträge zeigen ihr
   Vorschaubild, Einträge aus Meal ideas das Beispielfoto der Idee (`bild_url`), sonst ein Symbol.

## KI-Schnittstelle
`NutritionAi` (austauschbar). Auswahl über `AI_PROVIDER`:
- `auto` (Standard): Gemini, wenn `GEMINI_API_KEY` gesetzt ist, sonst `fake`
- `gemini`: `GeminiNutritionAi`, REST `generateContent` mit festem JSON-Schema. `GEMINI_MODEL` ist eine
  Liste, durch Komma getrennt (Standard `gemini-flash-latest,gemini-flash-lite-latest`). Beim ersten Aufruf lädt
  der Dienst die Modellliste des Keys und hängt verfügbare Flash-Modelle an (ohne Bild-, TTS-, Audio-Modelle),
  höchstens 4. Bei 429/500/503/504 wartet er 1 s und 3 s und versucht es erneut, danach nimmt er das nächste
  Modell; ein Modell mit 404 wird übersprungen. Höchstens 50 s je Anfrage. Ein gescheiterter Versuch zählt
  nicht zum Tageslimit; der Nutzer sieht „very busy“ (Überlastung) oder „free limit reached“ (Limit).
- Ausweich-KI `groq`: `GroqNutritionAi` (OpenAI-kompatible Chat-API, JSON-Modus, gleiche Prüfung der Antwort).
  Kommt nur dran, wenn alle Gemini-Modelle nicht verfügbar sind (`FallbackNutritionAi`). Braucht ein Modell, das
  Bilder versteht: `GROQ_MODEL` (Standard `meta-llama/llama-4-scout-17b-16e-instruct,meta-llama/llama-4-maverick-17b-128e-instruct`);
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
(Standard 5). Ist das Gemini-Kontingent selbst erschöpft (HTTP 429), sieht der Nutzer „try again in a few minutes“. Die Seite zeigt, wie viele Anfragen heute noch übrig sind. Scheitert eine
Anfrage, zählt sie nicht.

## Umgebungsvariablen
| Variable | Standard | Zweck |
|---|---|---|
| `JWT_SECRET` | – (Pflicht) | derselbe Wert wie im Haupt-Backend |
| `NUTRITION_DB_URL` | `jdbc:postgresql://localhost:5434/bebetter_nutrition` | eigene Datenbank |
| `BACKEND_URL` | `http://localhost:8080` | Haupt-Backend für `/profile` |
| `FRONTEND_URL` | `http://localhost:5173` | CORS |
| `AI_PROVIDER` | `auto` | KI-Anbieter (auto, gemini, fake) |
| `GEMINI_API_KEY` | – | Key aus aistudio.google.com, nur lokal setzen, nie committen |
| `GROQ_API_KEY` | – | optional, Ausweich-KI (console.groq.com, kostenlos) |
| `GROQ_MODEL` | Llama-4-Scout, Llama-4-Maverick | Groq-Modelle mit Bildverständnis |
| `PEXELS_API_KEY` | – | optional, Beispielfotos für Meal ideas (pexels.com/api, kostenlos); wird auch aus der lokalen `.env` gelesen |
| `GEMINI_MODEL` | `gemini-flash-latest,gemini-flash-lite-latest` | bevorzugte Modelle, dahinter automatische Ersatzmodelle |
| `NUTRITION_PORT` | `8081` | Port des Dienstes |

## Endpunkte (alle mit Bearer-Token, Rolle USER)
`GET /nutrition/status` · `POST /nutrition/consent` · `PUT /nutrition/preferences` · `GET /nutrition/targets` ·
`GET /nutrition/today` · `POST /nutrition/photo` (multipart `image`, nur Schätzung) · `POST /nutrition/plans` · `POST /nutrition/plans/{planId}/meals/{mealId}/eaten` ·
`POST /nutrition/log` (`source` manual oder photo) · `DELETE /nutrition/log/{id}` · `GET /nutrition/health` (offen) · `GET /nutrition/images/{id}` (offen, Beispielfotos)

## Bekannte Grenze
Die Logout-Sperrliste liegt nur im Haupt-Backend. Ein ausgeloggtes Token bleibt im Ernährungsdienst bis zu
seinem Ablauf gültig. Der Profilabruf über das Haupt-Backend schlägt dann aber fehl.
