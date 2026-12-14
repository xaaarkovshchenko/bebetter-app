import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const target = 'http://localhost:8080';
// Ernährungsdienst (eigener Microservice)
const nutritionTarget = 'http://localhost:8081';

// API-Aufrufe ans Backend
const api = {
  target,
  bypass: req => (req.headers.accept?.includes('text/html') ? '/index.html' : undefined),
};

export default defineConfig({
  plugins: [react()],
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
});