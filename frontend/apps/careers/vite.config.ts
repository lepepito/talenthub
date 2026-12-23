import { reactRouter } from '@react-router/dev/vite';
import { defineConfig } from 'vite';

export default defineConfig(({ mode }) => ({
  // Vitest n'a pas besoin du greffon de React Router.
  // Aucun fichier intégré en « data: » : la politique de sécurité n'autorise que nos propres adresses.
  build: { assetsInlineLimit: 0 },
  plugins: mode === 'test' ? [] : [reactRouter()],
}));
