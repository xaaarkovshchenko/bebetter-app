# BeBetter Fitness App

Fitness-Web-App mit persönlichem Trainingsplan (Projekt Web-Entwicklung, DHBW Mosbach).
React (SPA) ist die Nutzeroberfläche; Spring Boot liefert die JSON-API, eine GraphQL-Admin-API
und serverseitig gerenderte Thymeleaf-Adminseiten (MPA).

## Projektanforderungen – wo sie umgesetzt sind

| Kriterium | Umsetzung im Code |
|---|---|
| API-Design | REST/JSON, einheitliche Fehler (HTTP 400 + `message`, `errors`), Vertrag in `docs/API.md` |
| MPA | Adminbereich mit Thymeleaf: `/admin/overview`, `/admin/accounts`, Löschbestätigung, Logout (Session + CSRF) |
| SPA | React 19 + React Router: Registrierung, Login, Onboarding, Training, Markierungen, Profil |
| Backend | Spring Boot 3.5, JPA, Flyway V1–V14, Spring Security mit JWT, Planlogik, Wochenwechsel-Job |
| GraphQL | POST /graphql: Admin-Queries/Mutation nur ADMIN; myProfile/currentPlan nur USER |
| Integration | Eigener Übungskatalog in der Datenbank (V8), Übungs-GIFs aus ExerciseDB (V9, gecacht), Frontend↔Backend, Integrationstests mit PostgreSQL |
| Infrastruktur | Docker-PostgreSQL, GitHub-CI (Backend, Frontend, statische Probe), zwei Heroku-Apps, Heroku-Profil mit HTTPS-Cookies, Release mit Backup |

## Voraussetzungen
- Java 21, Maven 3.9, Node 22, npm, Git, Docker Desktop, IntelliJ.
- Mac: Terminal. Windows: PowerShell im IntelliJ-Terminal (Befehle siehe docs/SETUP.md).

## Lokal starten
Datenbank (Port 5433):

    docker compose up -d

Backend (eigenes Terminal; `JWT_SECRET` mit mindestens 32 Zeichen privat setzen):

    mvn -f backend/pom.xml spring-boot:run

Health: http://localhost:8080/health. Flyway führt V1–V14 aus, Hibernate validiert danach.

Frontend (zweites Terminal):

    cd frontend
    npm ci
    npm run dev

Ernährungsdienst (drittes Terminal, gleicher `JWT_SECRET` wie das Backend; Details in
[docs/ERNAEHRUNG.md](docs/ERNAEHRUNG.md)):

    mvn -f nutrition-service/pom.xml spring-boot:run

Health: http://localhost:8081/nutrition/health. `docker compose up -d` startet dafür die zweite
Datenbank `nutrition-db` (Port 5434).

Fotos für Meal ideas kommen von Openverse (Creative Commons) und brauchen keinen Key. Ein Foto pro
Gericht wird einmal geladen und im Ernährungsdienst gespeichert; Details in docs/ERNAEHRUNG.md.

Browser: http://localhost:5173. Lokal bleibt `VITE_API_URL` leer (Vite-Proxy); die Admin-Übergabe
nutzt dann http://localhost:8080. `FRONTEND_URL` ist lokal http://localhost:5173.

Admin einmalig lokal anlegen: `ADMIN_BOOTSTRAP_ENABLED=true`, `ADMIN_NAME`, `ADMIN_EMAIL`,
`ADMIN_PASSWORD` nur privat im Terminal bzw. in der Run-Konfiguration setzen, einmal starten,
danach `ADMIN_BOOTSTRAP_ENABLED` und `ADMIN_PASSWORD` wieder entfernen.

## Hosting
Eigener Server mit Docker Compose und automatischem HTTPS: [docs/HOSTING.md](docs/HOSTING.md). Mit Heroku-Guthaben und Cloudflare Pages: [docs/HOSTING-HEROKU.md](docs/HOSTING-HEROKU.md).
Telegram-Bot (Erinnerungen, heutiges Training, Kalorien aus Fotos): [docs/TELEGRAM.md](docs/TELEGRAM.md).

## Tests
Testdatenbank `bebetter_test` (einmalig angelegt, siehe docs/SETUP.md).

    mvn -B -f backend/pom.xml clean verify
    mvn -B -f nutrition-service/pom.xml clean verify
    cd frontend
    npm ci
    npm test
    npm run build
    npm run test:static


## Betrieb (Heroku)
Zwei Apps (Backend mit PostgreSQL, Frontend), Monorepo-Buildpack + heroku/java bzw. heroku/nodejs,
`APP_BASE=backend` bzw. `frontend`, manuelle Deployments. Backend mit `SPRING_PROFILES_ACTIVE=heroku` (schaltet das Produktionsprofil
`prod` mit ein). Bei jedem anderen Hoster `SPRING_PROFILES_ACTIVE=prod` setzen: dann gibt es keine
Standardpasswörter, und die Datenbank-Zugangsdaten müssen als Umgebungsvariablen gesetzt sein
(`DB_URL`, `DB_USERNAME`, `DB_PASSWORD` bzw. `SPRING_DATASOURCE_*`, beim Ernährungsdienst `NUTRITION_DB_*`,
`BACKEND_URL`, `FRONTEND_URL`).
Details: docs/RELEASE.md, Ergebnisse: docs/RELEASE-PROTOKOLL.md.

## Umfang und Grenzen
Trainingslogik v2 (eigener Übungskatalog, Gewichtssteigerung aus erreichten Wiederholungen, Bestleistungen, Alternativen,
Wochen-Simulation für freigegebene Nutzer): siehe [docs/TRAININGSLOGIK.md](docs/TRAININGSLOGIK.md).
Die Sprint-Dokumente unter `docs/` beschreiben den Stand der Uni-Abgabe (noch mit ExerciseDB).

Die Admin-Session liegt im Backendprozess (nach Neustart neu anmelden); die Logout-Sperrliste liegt in der Datenbank.

## Dokumente
[API](docs/API.md) · [Setup](docs/SETUP.md) · [Nutzerhandbuch](docs/NUTZERHANDBUCH.md) · 
[Sprint-6-Abnahme](docs/SPRINT-6-abnahme.md) · 
[Deployment und App-Adressen](docs/DEPLOYMENT.md) · [Release](docs/RELEASE.md) · 
[Release-Protokoll](docs/RELEASE-PROTOKOLL.md) · [Ernährung](docs/ERNAEHRUNG.md) · [docs/KI-LOG.md](docs/KI-LOG.md)

Secrets, Tokens, Passwörter und Datenbankadressen werden nie committed.