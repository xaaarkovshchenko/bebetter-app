# Hosting auf Heroku (Guthaben nutzen) + Cloudflare Pages

Aufteilung mit den geringsten Kosten:

| Teil | Wo | Kosten/Monat |
|---|---|---|
| Frontend (React, statische Dateien) | Cloudflare Pages Free | 0 $ |
| Backend + Telegram-Bot | Heroku, 1 × Basic-Dyno (immer an) | 7 $ |
| Ernährungsdienst | Heroku, 1 × Basic-Dyno | 7 $ |
| Datenbank | 1 × Heroku Postgres Essential-0, von beiden Apps geteilt | 5 $ |
| **Summe** | | **ca. 19 $** |

Die Preise sind fest und hängen nicht von der Zahl der Nutzer ab. Mit 312 $ Guthaben reicht das etwa
16 Monate. Ein Dyno hat 512 MB RAM; das Backend belegte im Test rund 290 MB, der Ernährungsdienst
rund 200 MB. Das passt, ist aber knapp: bei Speicherfehlern (R14/R15 im Log) auf Standard-2X wechseln
oder zu Hetzner ziehen (docs/HOSTING.md, derselbe Code).

Warum Basic und nicht Eco: Eco-Dynos schlafen nach 30 Minuten. Das Backend muss immer laufen, weil der
Telegram-Bot Nachrichten abholt.

Gemeinsame Datenbank: Das Backend nutzt das Schema `public`, der Ernährungsdienst ein eigenes Schema
`nutrition` (`NUTRITION_DB_SCHEMA`). Beide Dienste behalten ihre eigenen Flyway-Migrationen.
Essential-0 erlaubt 20 Verbindungen, deshalb bekommt jede App höchstens 8 (siehe unten).

## 0. Vorbereitung (einmalig, auf dem Mac)

    brew tap heroku/brew && brew install heroku
    heroku login

Namen müssen weltweit eindeutig sein; unten stehen `bebetter-api-XYZ` und `bebetter-food-XYZ` als
Beispiele, XYZ durch etwas Eigenes ersetzen. **Region `eu`** (Irland): später nicht änderbar.
Geheimnis erzeugen: `openssl rand -base64 48 | tr -d '/+='` (ein Wert, in beiden Apps gleich).

## 1. Backend-App mit Datenbank

    heroku create bebetter-api-XYZ --region eu --stack container
    heroku ps:type web=basic -a bebetter-api-XYZ
    heroku addons:create heroku-postgresql:essential-0 -a bebetter-api-XYZ
    heroku config:set -a bebetter-api-XYZ \
      SPRING_PROFILES_ACTIVE=prod \
      JWT_SECRET='<Geheimnis>' \
      SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=8

## 2. Ernährungsdienst-App, gleiche Datenbank

    heroku create bebetter-food-XYZ --region eu --stack container
    heroku ps:type web=basic -a bebetter-food-XYZ
    heroku addons -a bebetter-api-XYZ          # Name der Datenbank notieren, z. B. postgresql-curved-12345
    heroku addons:attach postgresql-curved-12345 -a bebetter-food-XYZ --as DATABASE
    heroku config:set -a bebetter-food-XYZ \
      SPRING_PROFILES_ACTIVE=prod \
      NUTRITION_DB_SCHEMA=nutrition \
      JWT_SECRET='<dasselbe Geheimnis>' \
      SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=8 \
      BACKEND_URL=https://bebetter-api-XYZ-<hash>.herokuapp.com \
      GEMINI_API_KEY='<Key>'

Die genaue Adresse jeder App zeigt `heroku apps:info -a <name>` unter „Web URL“.

## 3. Frontend bei Cloudflare Pages

1. https://dash.cloudflare.com → *Workers & Pages* → *Create* → *Pages* → *Connect to Git* →
   Repository `bebetter-app`.
2. Einstellungen:
   - Production branch: `main`
   - Root directory: `frontend`
   - Build command: `npm ci && npm run build`
   - Build output directory: `dist`
   - Environment variables: `NODE_VERSION=22`,
     `VITE_API_URL=https://<Backend-Adresse>`, `VITE_NUTRITION_URL=https://<Ernährungsdienst-Adresse>`
     (beide ohne `/` am Ende).
3. Deploy. Die Adresse ist `https://<projekt>.pages.dev`. Der Build schreibt automatisch eine
   `_headers`-Datei mit der Content-Security-Policy; unbekannte Pfade liefern `index.html` (SPA).

Danach in beiden Heroku-Apps die Adresse der App eintragen (CORS) und neu starten:

    heroku config:set -a bebetter-api-XYZ  FRONTEND_URL=https://<projekt>.pages.dev
    heroku config:set -a bebetter-food-XYZ FRONTEND_URL=https://<projekt>.pages.dev

## 4. Deployen (Backend und Ernährungsdienst)

Heroku baut das Dockerfile selbst (`heroku.yml` in `backend/` und `nutrition-service/`), du brauchst
kein lokales Docker. Weil Backend und Ernährungsdienst im selben Repository liegen, wird je nur der
Unterordner hochgeladen. Im Repository-Hauptordner, auf `main` (nach dem Merge):

    heroku git:remote -a bebetter-api-XYZ  -r heroku-api
    heroku git:remote -a bebetter-food-XYZ -r heroku-food
    git push heroku-api  "$(git subtree split --prefix backend main)":refs/heads/main --force
    git push heroku-food "$(git subtree split --prefix nutrition-service main)":refs/heads/main --force
    heroku ps:scale web=1 -a bebetter-api-XYZ
    heroku ps:scale web=1 -a bebetter-food-XYZ
    heroku logs --tail -a bebetter-api-XYZ

(`--force` betrifft nur das Heroku-Remote, nicht GitHub.) Prüfen:

    curl https://<Backend-Adresse>/health
    curl https://<Ernährungsdienst-Adresse>/nutrition/health

Weitere Updates: dieselben zwei `git push`-Zeilen.

## 5. Admin, Telegram

- Admin einmalig anlegen: `heroku config:set -a bebetter-api-XYZ ADMIN_BOOTSTRAP_ENABLED=true ADMIN_NAME=… ADMIN_EMAIL=… ADMIN_PASSWORD=…`,
  warten bis die App neu gestartet ist, dann `heroku config:unset -a bebetter-api-XYZ ADMIN_BOOTSTRAP_ENABLED ADMIN_NAME ADMIN_EMAIL ADMIN_PASSWORD`.
- Telegram (docs/TELEGRAM.md): `heroku config:set -a bebetter-api-XYZ TELEGRAM_BOT_TOKEN=… TELEGRAM_BOT_USERNAME=… NUTRITION_URL=https://<Ernährungsdienst-Adresse>`.
  Nur das Backend darf den Bot-Token haben, und es darf nur eine Instanz laufen (`web=1`).
  Heroku startet Dynos täglich neu; Telegram liefert dabei nicht abgeholte Nachrichten nach. Fällt ein
  Neustart genau auf eine volle Stunde, kann eine Erinnerung ausfallen.

## 6. Sicherungen

Heroku-Backups der Essential-Stufe bitte in der Heroku-Console unter der Datenbank prüfen (Umfang
ändert sich). Zusätzlich ein Dump auf den Mac, z. B. wöchentlich:

    heroku pg:backups:capture -a bebetter-api-XYZ
    heroku pg:backups:download -a bebetter-api-XYZ

## 7. Später zu Hetzner umziehen

    heroku pg:backups:capture -a bebetter-api-XYZ && heroku pg:backups:download -a bebetter-api-XYZ
    # latest.dump auf den Server kopieren und mit pg_restore einspielen (Schemas public und nutrition)

Danach nach docs/HOSTING.md. Dort laufen zwei getrennte Datenbanken: die Tabellen aus dem Schema
`nutrition` landen dann in der Datenbank `bebetter_nutrition` (Schema `public`).

## Vor dem öffentlichen Start

Wie in docs/HOSTING.md: Impressum-Daten (`frontend/src/legal/operator.js`), Gemini-Billing, Groq-AVV.
Heroku und Cloudflare brauchen zusätzlich einen Auftragsverarbeitungsvertrag (in deren Konten abschließen)
und müssen in der Datenschutzerklärung stehen.
