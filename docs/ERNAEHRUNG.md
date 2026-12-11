# Ernährung (nutrition-service)

Eigener Microservice im Ordner `nutrition-service/` (Spring Boot 3.5, Java 21, Port 8081) mit eigener
Datenbank `bebetter_nutrition` (Container `nutrition-db`, Port 5434). Das Haupt-Backend bleibt unverändert.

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
5. Tagebuch: „I ate this“ übernimmt eine Plan-Mahlzeit, eigene Einträge sind manuell möglich.

## KI-Schnittstelle
`NutritionAi` (austauschbar). Auswahl über `AI_PROVIDER`:
- `fake` (Standard): feste Rezepte, auf die Ziele skaliert, ohne Internet und ohne Key
- `gemini`: folgt im nächsten PR (`GEMINI_API_KEY`, `GEMINI_MODEL`)

Regeln für echte KI-Anbieter (`AiRules`): nur Fitness- und Ernährungsthemen, sonst keine Antwort; keine
Auskunft über andere Nutzer, App-Interna oder Sicherheit. An die KI gehen nur Ziele und Antworten des
angemeldeten Nutzers, nie Name, E-Mail oder IDs. Freitext (Abneigungen) prüft `InputGuard`: nur kurze
Lebensmittelnamen, typische Umlenkungsversuche („ignore“, „prompt“, „password“ …) werden abgelehnt.

## Tageslimits
Pro Nutzer und Tag (Europe/Berlin): `NUTRITION_PLANS_PER_DAY` (Standard 5), `NUTRITION_PHOTOS_PER_DAY`
(Standard 20, ab Foto-PR). Die Seite zeigt, wie viele Anfragen heute noch übrig sind. Scheitert eine
Anfrage, zählt sie nicht.

## Umgebungsvariablen
| Variable | Standard | Zweck |
|---|---|---|
| `JWT_SECRET` | – (Pflicht) | derselbe Wert wie im Haupt-Backend |
| `NUTRITION_DB_URL` | `jdbc:postgresql://localhost:5434/bebetter_nutrition` | eigene Datenbank |
| `BACKEND_URL` | `http://localhost:8080` | Haupt-Backend für `/profile` |
| `FRONTEND_URL` | `http://localhost:5173` | CORS |
| `AI_PROVIDER` | `fake` | KI-Anbieter |
| `NUTRITION_PORT` | `8081` | Port des Dienstes |

## Endpunkte (alle mit Bearer-Token, Rolle USER)
`GET /nutrition/status` · `POST /nutrition/consent` · `PUT /nutrition/preferences` · `GET /nutrition/targets` ·
`GET /nutrition/today` · `POST /nutrition/plans` · `POST /nutrition/plans/{planId}/meals/{mealId}/eaten` ·
`POST /nutrition/log` · `DELETE /nutrition/log/{id}` · `GET /nutrition/health` (offen)

## Bekannte Grenze
Die Logout-Sperrliste liegt nur im Haupt-Backend. Ein ausgeloggtes Token bleibt im Ernährungsdienst bis zu
seinem Ablauf gültig. Der Profilabruf über das Haupt-Backend schlägt dann aber fehl.
