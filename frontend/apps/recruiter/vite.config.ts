import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // En développement, l'API Spring tourne à côté : le navigateur ne voit qu'une seule origine.
    proxy: { '/api': process.env.API_URL ?? 'http://localhost:8080' },
  },
  build: {
    chunkSizeWarningLimit: 900,
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['src/test/setup.ts'],
    css: false,
  },
});
