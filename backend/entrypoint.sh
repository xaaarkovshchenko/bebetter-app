#!/bin/sh
# Startskript des Containers.
# Heroku Postgres liefert DATABASE_URL=postgres://user:pass@host:port/db. Die App erwartet JDBC-Variablen
# (DB_URL, DB_USERNAME, DB_PASSWORD). Gesetzt wird das nur, wenn DATABASE_URL da ist; mit Docker Compose
# gibt es diese Variable nicht, dort stehen die JDBC-Werte direkt in der Compose-Datei.
set -eu
PREFIX="${DB_VAR_PREFIX:-DB}"
if [ -n "${DATABASE_URL:-}" ]; then
  rest="${DATABASE_URL#*://}"
  creds="${rest%%@*}"
  hostpart="${rest#*@}"
  export "${PREFIX}_URL=jdbc:postgresql://${hostpart}?sslmode=require"
  export "${PREFIX}_USERNAME=${creds%%:*}"
  export "${PREFIX}_PASSWORD=${creds#*:}"
  unset DATABASE_URL
fi
# Heroku-Dyno (Basic) hat 512 MB: Heap begrenzen, einfacher Garbage Collector
# shellcheck disable=SC2086
exec java ${JAVA_OPTS:--XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k} -jar /app/app.jar
