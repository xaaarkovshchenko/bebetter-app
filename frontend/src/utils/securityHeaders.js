// Sicherheits-Header für das ausgelieferte Frontend (serve liest dist/serve.json, siehe vite.config.js).
// Die Content-Security-Policy erlaubt Skripte nur von der eigenen Adresse und Verbindungen nur zum
// eigenen Backend: Selbst wenn fremder Code eingeschleust würde, könnte er nichts nachladen
// und das Login-Token nicht an einen fremden Server schicken.

/** Reine Origin (https://host:port) einer Backend-Adresse, oder null. */
export function originOf(url) {
  if (!url) return null;
  try {
    const parsed = new URL(url);
    return ['http:', 'https:'].includes(parsed.protocol) ? parsed.origin : null;
  } catch {
    return null;
  }
}

/**
 * Content-Security-Policy; apiUrl = VITE_API_URL (leer: Backend lokal auf Port 8080),
 * nutritionUrl = VITE_NUTRITION_URL (nur wenn der Ernährungsdienst eine eigene Adresse hat).
 */
export function contentSecurityPolicy(apiUrl, nutritionUrl) {
  const api = originOf(apiUrl) || 'http://localhost:8080';
  const nutrition = originOf(nutritionUrl);
  const connect = nutrition && nutrition !== api ? `${api} ${nutrition}` : api;
  return [
    "default-src 'self'",
    "script-src 'self'",
    // React setzt style-Attribute (z. B. Fortschrittsbalken) → inline-Styles nötig, Skripte nicht
    "style-src 'self' 'unsafe-inline'",
    // Übungs-GIFs, Mahlzeitenfotos und Avatare kommen von verschiedenen HTTPS-Quellen oder als data:/blob:
    "img-src 'self' data: blob: https:",
    "font-src 'self' data:",
    `connect-src 'self' ${connect}`,
    // Admin-Login schickt ein Formular ans Backend (/admin/sso)
    `form-action 'self' ${api}`,
    "frame-ancestors 'none'",
    "base-uri 'self'",
    "object-src 'none'",
  ].join('; ');
}

export function securityHeaders(apiUrl, nutritionUrl) {
  return [
    { key: 'Content-Security-Policy', value: contentSecurityPolicy(apiUrl, nutritionUrl) },
    // Browser nutzen ein Jahr lang nur HTTPS (wirkt erst, wenn die Seite über HTTPS geladen wurde)
    { key: 'Strict-Transport-Security', value: 'max-age=31536000; includeSubDomains' },
    { key: 'X-Frame-Options', value: 'DENY' },
    { key: 'X-Content-Type-Options', value: 'nosniff' },
    { key: 'Referrer-Policy', value: 'strict-origin-when-cross-origin' },
    { key: 'Permissions-Policy', value: 'camera=(self), microphone=(), geolocation=(), payment=()' },
  ];
}

/** Inhalt von dist/serve.json (Format des Pakets "serve"). */
export function serveConfig(apiUrl, nutritionUrl) {
  return {
    headers: [{ source: '**', headers: securityHeaders(apiUrl, nutritionUrl) }],
  };
}


/** Inhalt von dist/_headers (Format von Cloudflare Pages und Netlify): dieselben Header wie serve.json. */
export function headersFile(apiUrl, nutritionUrl) {
  const lines = securityHeaders(apiUrl, nutritionUrl).map(h => `  ${h.key}: ${h.value}`);
  return `/*\n${lines.join('\n')}\n`;
}
