# Frontend-Image für das Hosting. VITE_API_URL wird beim Bauen fest eingebaut
# (z. B. https://api.example.de) und landet auch in der Content-Security-Policy (dist/serve.json).
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
ARG VITE_API_URL
# Nur nötig, wenn der Ernährungsdienst eine eigene Adresse hat (Heroku), sonst leer lassen
ARG VITE_NUTRITION_URL=""
RUN test -n "$VITE_API_URL" || (echo "VITE_API_URL fehlt" && exit 1)
ENV VITE_API_URL=$VITE_API_URL
ENV VITE_NUTRITION_URL=$VITE_NUTRITION_URL
RUN npm run build

FROM node:22-alpine
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --omit=dev && npm cache clean --force
COPY --from=build /app/dist ./dist
USER node
EXPOSE 3000
ENV PORT=3000
# serve liest dist/serve.json (Sicherheits-Header) und liefert für unbekannte Pfade index.html (SPA)
# Heroku setzt PORT selbst
CMD ["sh", "-c", "exec npx serve -s dist -l tcp://0.0.0.0:${PORT}"]
