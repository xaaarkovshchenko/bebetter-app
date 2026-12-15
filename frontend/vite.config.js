import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import { serveConfig } from './src/utils/securityHeaders.js';

const target = 'http://localhost:8080';
// Ernährungsdienst (eigener Microservice)
const nutritionTarget = 'http://localhost:8081';

// API-Aufrufe ans Backend
const api = {
  target,
  bypass: req => (req.headers.accept?.includes('text/html') ? '/index.html' : undefined),
};

// Schreibt beim Build dist/serve.json mit den Sicherheits-Headern (serve liest sie beim Ausliefern)
function securityHeaders(apiUrl) {
  return {
    name: 'bebetter-security-headers',
    apply: 'build',
    generateBundle() {
      this.emitFile({ type: 'asset', fileName: 'serve.json', source: JSON.stringify(serveConfig(apiUrl), null, 2) });
    },
  };
}

export default defineConfig(({ mode }) => ({
  plugins: [react(), securityHeaders(loadEnv(mode, process.cwd(), 'VITE_').VITE_API_URL)],
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/health': target,
      '/users': api,
      '/auth': api,
      '/profile': api,
      '/account': api,
      '/body': api,
      '/plans': api,
      '/marks': api,
      '/records': api,
      '/favorites': api,
      '/catalog': api,
      '/simulation': api,
      '/nutrition': { ...api, target: nutritionTarget },
    },
  },
}));
