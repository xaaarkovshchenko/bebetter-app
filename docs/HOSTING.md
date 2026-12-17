# Hosting auf einem eigenen Server (Hetzner)

> Alternative mit Heroku-Guthaben und Cloudflare Pages (ca. 19 $/Monat): [HOSTING-HEROKU.md](HOSTING-HEROKU.md).

Alle Teile laufen auf **einem** kleinen Server mit Docker Compose:

| Dienst | Aufgabe | von außen erreichbar |
|---|---|---|
| caddy | HTTPS (Let's Encrypt, automatisch) und Weiterleitung | ja, Ports 80/443 |
| frontend | React-App (`serve`, Sicherheits-Header aus `dist/serve.json`) | nur über Caddy |
| backend | Spring Boot API + Admin-Seiten | nur über Caddy |
| nutrition | Ernährungsdienst (Gemini/Groq) | nur über Caddy (`/nutrition/*`) |
| db, nutrition-db | PostgreSQL 16, je Dienst eine Datenbank | nein |

Zwei Adressen: `APP_DOMAIN` für die App und `API_DOMAIN` für die API. Getrennt, weil die App
Seiten wie `/profile` oder `/nutrition` hat, die es in der API mit gleichem Pfad gibt.

Dateien: `deploy/docker-compose.prod.yml`, `deploy/Caddyfile`, `deploy/.env.example`,
`deploy/backup.sh`, Dockerfiles in `backend/`, `nutrition-service/`, `frontend/`.

Gemessener Speicherbedarf (Leerlauf): Backend ~300 MB, Ernährungsdienst ~200 MB, beide Datenbanken
~110 MB, Frontend ~50 MB. Ein Server mit 4 GB RAM (Hetzner CX23) reicht.

## 1. Server anlegen (einmalig, im Browser)

1. Konto bei https://console.hetzner.com anlegen, Projekt „BeBetter“.
2. Auf dem Mac einen SSH-Schlüssel erzeugen, falls noch keiner da ist:
   `ssh-keygen -t ed25519` und den Inhalt von `~/.ssh/id_ed25519.pub` in Hetzner unter
   *Security → SSH Keys* einfügen.
3. Server erstellen: Standort Nürnberg oder Falkenstein, Image **Ubuntu 24.04**, Typ **CX23**,
   IPv4 an, SSH-Schlüssel auswählen. Optional *Backups* (+20 %).
4. Firewall in Hetzner anlegen und dem Server zuweisen: eingehend nur TCP 22, 80, 443 und UDP 443.
5. AVV (Auftragsverarbeitungsvertrag) in der Hetzner Console abschließen (Datenschutz).

## 1b. Alternative: Oracle Cloud Always Free (0 €)

Gleicher Aufbau wie bei Hetzner, nur Schritt 1 sieht anders aus. Stand Dezember 2026 gibt Oracle
dauerhaft kostenlos bis zu 2 ARM-CPUs und 12 GB RAM (Oracle kann das ändern, siehe unten).

1. Konto auf https://cloud.oracle.com anlegen. Als Heimatregion **Frankfurt** wählen (EU, lässt sich
   später nicht ändern). Eine Kreditkarte ist nur zur Prüfung nötig; im Always-Free-Rahmen entstehen
   keine Kosten.
2. *Compute → Instances → Create instance*: Image **Ubuntu 24.04**, Shape **VM.Standard.A1.Flex**
   (Ampere/ARM) mit 2 OCPU und 12 GB RAM, SSH-Schlüssel hochladen, öffentliche IPv4 zuweisen.
   Meldet Oracle „Out of capacity“, später oder in einer anderen Verfügbarkeitsdomäne erneut versuchen.
3. Ports freigeben, in **zwei** Schichten:
   - Oracle-Netz: *Networking → Virtual Cloud Networks → dein VCN → Security Lists → Add Ingress Rules*:
     Quelle `0.0.0.0/0`, TCP 80 und 443 sowie UDP 443.
   - Auf dem Server (Oracles Ubuntu-Image blockiert sonst alles außer SSH):

         sudo iptables -I INPUT 5 -p tcp --dport 80 -j ACCEPT
         sudo iptables -I INPUT 5 -p tcp --dport 443 -j ACCEPT
         sudo iptables -I INPUT 5 -p udp --dport 443 -j ACCEPT
         sudo netfilter-persistent save

4. Weiter mit Schritt 2 unten (Adresse wählen). Der Login-Benutzer heißt dort `ubuntu`, nicht `root`:
   `ssh ubuntu@<IP>`, danach vor den Docker-Befehlen jeweils `sudo` verwenden.

Die Images laufen unverändert auf ARM (Postgres, Temurin, Node und Caddy haben ARM-Varianten); der
erste Bau auf dem Server testet das. Hinweise:

- Oracle hat die Grenzen am 15.06.2026 ohne Ankündigung halbiert und kann das wiederholen. Deshalb
  die Sicherungen aus Schritt 8 auch auf den eigenen Rechner kopieren.
- Bei Ausfall oder Sperrung: dieselbe Anleitung auf einem Hetzner-Server (ca. 7 €/Monat), Dump
  einspielen, fertig.

## 2. Adresse wählen

- **Ohne Domain:** `sslip.io` löst jede IP auf. Bei der IP `203.0.113.10`:
  `APP_DOMAIN=203-0-113-10.sslip.io`, `API_DOMAIN=api.203-0-113-10.sslip.io`.
- **Mit eigener Domain:** zwei DNS-A-Einträge auf die Server-IP, z. B. `app.example.de` und
  `api.example.de`.

## 3. Server einrichten (Terminal auf dem Mac)

    ssh root@<SERVER-IP>
    curl -fsSL https://get.docker.com | sh
    git clone https://github.com/xaaarkovshchenko/bebetter-app.git /opt/bebetter
    cd /opt/bebetter/deploy
    cp .env.example .env
    # Geheimnisse erzeugen und in .env eintragen:
    for v in DB_PASSWORD NUTRITION_DB_PASSWORD JWT_SECRET; do echo "$v=$(openssl rand -base64 48 | tr -d '/+=')"; done
    nano .env      # APP_DOMAIN, API_DOMAIN, die drei Geheimnisse, GEMINI_API_KEY eintragen
    chmod 600 .env

## 4. Starten

    cd /opt/bebetter/deploy
    docker compose -f docker-compose.prod.yml up -d --build

Der erste Bau dauert einige Minuten (Maven + npm). Danach prüfen:

    docker compose -f docker-compose.prod.yml ps
    curl https://<API_DOMAIN>/health
    curl https://<API_DOMAIN>/nutrition/health

Die App läuft unter `https://<APP_DOMAIN>`.

## 5. Admin einmalig anlegen

In `.env` die vier `ADMIN_*`-Zeilen einkommentieren und ausfüllen, dann
`docker compose -f docker-compose.prod.yml up -d backend`. Nach dem Login als Admin die vier Zeilen
wieder löschen und noch einmal `up -d backend` ausführen.

## 6. Telegram-Bot (optional)

Token von @BotFather und Bot-Namen in `.env` eintragen (`TELEGRAM_BOT_TOKEN`, `TELEGRAM_BOT_USERNAME`),
dann `docker compose -f docker-compose.prod.yml up -d backend`. Details: [TELEGRAM.md](TELEGRAM.md).

## 7. Aktualisieren

    cd /opt/bebetter && git pull
    cd deploy && docker compose -f docker-compose.prod.yml up -d --build

Flyway führt neue Migrationen beim Start des Backends bzw. Ernährungsdienstes aus.

## 8. Sicherungen

`deploy/backup.sh` schreibt beide Datenbanken nach `~/bebetter-backups` (14 Tage). Täglich um 3 Uhr:

    crontab -e
    0 3 * * * /opt/bebetter/deploy/backup.sh

Wiederherstellen (Beispiel Hauptdatenbank):

    gunzip -c ~/bebetter-backups/bebetter_<STAND>.sql.gz | docker compose -f docker-compose.prod.yml exec -T db psql -U bebetter bebetter

Die Dumps liegen auf demselben Server. Für den Ausfall des ganzen Servers zusätzlich Hetzner-Backups
einschalten oder die Dateien regelmäßig auf den Mac kopieren (`scp`).

## 9. Logs

    docker compose -f docker-compose.prod.yml logs -f backend
    docker compose -f docker-compose.prod.yml logs -f nutrition

## Vor dem öffentlichen Start

- `frontend/src/legal/operator.js` ausfüllen (Impressum/Datenschutz).
- Gemini-Billing aktivieren (Free Tier ist für EU-Nutzer nicht erlaubt), Groq nur mit AVV.
- AVV mit Hetzner abschließen.
