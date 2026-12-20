# Hosting auf Heroku (Guthaben nutzen) + Cloudflare Pages

Aufteilung mit den geringsten Kosten:

| Teil | Wo | Kosten/Monat |
|---|---|---|
| Frontend (React, statische Dateien) | Cloudflare (Workers Static Assets) Free | 0 $ |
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

Jede Zeile einzeln ausführen (lange, mehrzeilige Befehle werden beim Einfügen im Terminal gern getrennt).

    export API=bebetter-api-XYZ
    export FOOD=bebetter-food-XYZ
    export JWT=$(openssl rand -base64 48 | tr -d '/+=')

    heroku create $API --region eu --stack container
    heroku addons:create heroku-postgresql:essential-0 -a $API
    heroku config:set -a $API SPRING_PROFILES_ACTIVE=prod
    heroku config:set -a $API SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=8
    heroku config:set -a $API JWT_SECRET="$JWT" > /dev/null
    heroku config:set -a $API GEMINI_API_KEY='<Key>' > /dev/null   # Übungsanleitungen auf DE/RU/UK

**Geheimnisse immer mit `> /dev/null` setzen:** `heroku config:set` gibt den gesetzten Wert sonst im Klartext
im Terminal aus (und `config:get` ebenso). Ausgaben davon nie teilen. Der Dyno-Typ wird erst nach dem ersten
Deploy gesetzt (Schritt 4), vorher gibt es noch keinen Web-Prozess.

## 2. Ernährungsdienst-App, gleiche Datenbank

    heroku addons -a $API          # Name der Datenbank notieren, z. B. postgresql-curved-12345
    heroku create $FOOD --region eu --stack container
    heroku addons:attach postgresql-curved-12345 -a $FOOD --as DATABASE
    heroku config:set -a $FOOD SPRING_PROFILES_ACTIVE=prod
    heroku config:set -a $FOOD NUTRITION_DB_SCHEMA=nutrition
    heroku config:set -a $FOOD SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=8
    heroku config:set -a $FOOD JWT_SECRET="$JWT" > /dev/null
    heroku config:set -a $FOOD BACKEND_URL=https://<Backend-Adresse>
    heroku config:set -a $FOOD GEMINI_API_KEY='<Key>' > /dev/null
    heroku config:set -a $FOOD GROQ_API_KEY='<Key>' > /dev/null    # Ausweich-KI, optional
    heroku config:set -a $API NUTRITION_URL=https://<Ernährungsdienst-Adresse>

Die genaue Adresse jeder App zeigt `heroku apps:info -a <name>` unter „Web URL“ (oder die Zeile nach
`heroku create`).

## 3. Frontend bei Cloudflare

Cloudflare baut das Frontend aus dem GitHub-Repository und liefert `frontend/dist` aus
(`frontend/wrangler.jsonc`: Workers Static Assets, kostenlos).

1. https://dash.cloudflare.com → *Workers & Pages* → *Create* → *Import a repository* (bzw. *Connect to Git*)
   → Repository `bebetter-app`. Der Projektname muss `bebetter-app` sein (steht in `wrangler.jsonc`).
2. Einstellungen:
   - Production branch: `main`
   - **Root directory: `frontend`** (nicht `/`)
   - Build command: `npm ci && npm run build`
   - Deploy command: `npx wrangler deploy`
3. **Build variables** (nicht Runtime-Variablen), ohne `/` am Ende:
   - `NODE_VERSION` = `22`
   - `VITE_API_URL` = `https://<Backend-Adresse>`
   - `VITE_NUTRITION_URL` = `https://<Ernährungsdienst-Adresse>`
4. Deploy. Die Adresse ist `https://bebetter-app.<konto>.workers.dev`. Der Build schreibt automatisch eine
   `_headers`-Datei mit der Content-Security-Policy; unbekannte Pfade liefern `index.html` (SPA).
   Variablen später ändern: *Settings → Build → Variables*, danach neu bauen lassen (sie werden fest eingebaut).

Danach in beiden Heroku-Apps die Adresse der App eintragen (CORS) und neu starten:

    heroku config:set -a bebetter-api-XYZ  FRONTEND_URL=https://<Frontend-Adresse>
    heroku config:set -a bebetter-food-XYZ FRONTEND_URL=https://<Frontend-Adresse>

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
    heroku ps:type web=basic -a bebetter-api-XYZ
    heroku ps:type web=basic -a bebetter-food-XYZ
    heroku logs --tail -a bebetter-api-XYZ

(`--force` betrifft nur das Heroku-Remote, nicht GitHub.) Prüfen:

    curl https://<Backend-Adresse>/health
    curl https://<Ernährungsdienst-Adresse>/nutrition/health

Weitere Updates: dieselben zwei `git push`-Zeilen.

## 5. Admin, Telegram

- Admin einmalig anlegen: `heroku config:set -a bebetter-api-XYZ ADMIN_BOOTSTRAP_ENABLED=true ADMIN_NAME=… ADMIN_EMAIL=… ADMIN_PASSWORD=… > /dev/null`,
  warten bis die App neu gestartet ist, dann `heroku config:unset -a bebetter-api-XYZ ADMIN_BOOTSTRAP_ENABLED ADMIN_NAME ADMIN_EMAIL ADMIN_PASSWORD`.
- Telegram (docs/TELEGRAM.md): `heroku config:set -a bebetter-api-XYZ TELEGRAM_BOT_TOKEN=… TELEGRAM_BOT_USERNAME=… > /dev/null`.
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
