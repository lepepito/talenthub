// Serveur de production : fichiers statiques, en-têtes de sécurité, rendu des pages.
import { randomBytes } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { createRequestHandler } from '@react-router/express';
import compression from 'compression';
import express from 'express';

// Un CV de 10 Mo et quelques champs ; au-delà, la requête est refusée sans être lue.
const MAX_BODY = 12 * 1024 * 1024;

const client = fileURLToPath(new URL('./build/client', import.meta.url));
const build = await import('./build/server/index.js');
const app = express();
app.disable('x-powered-by');
// Derrière le proxy de l'hébergeur, l'adresse du visiteur vient de X-Forwarded-For.
app.set('trust proxy', process.env.TRUST_PROXY ?? 'loopback, linklocal, uniquelocal');
app.use(compression());

app.get('/healthz', (_request, response) => response.send('ok'));
app.use('/assets', express.static(`${client}/assets`, { immutable: true, maxAge: '1y' }));
app.use(express.static(client, { maxAge: '1h' }));

app.use((request, response, next) => {
  const nonce = randomBytes(16).toString('base64');
  response.locals.nonce = nonce;
  const personal =
    request.path.startsWith('/suivi/') ||
    request.path.startsWith('/mes-donnees/') ||
    request.path.startsWith('/signature/') ||
    request.path.startsWith('/test/') ||
    /^(\/[a-z0-9-]+)?\/espace(\/|\.data$|$)/.test(request.path);
  response.set({
    'Content-Security-Policy': [
      "default-src 'self'",
      `script-src 'self' 'nonce-${nonce}'`,
      "style-src 'self' 'unsafe-inline'",
      "img-src 'self' data:",
      "font-src 'self'",
      "connect-src 'self'",
      "form-action 'self'",
      "frame-ancestors 'none'",
      "base-uri 'self'",
    ].join('; '),
    'X-Content-Type-Options': 'nosniff',
    // Les liens de suivi et de données sont personnels : leur adresse ne doit partir nulle part.
    'Referrer-Policy': personal ? 'no-referrer' : 'strict-origin-when-cross-origin',
    ...(personal ? { 'Cache-Control': 'no-store' } : {}),
  });
  if (request.method === 'POST') {
    const length = Number(request.headers['content-length']);
    if (!Number.isFinite(length) || length > MAX_BODY) {
      response.status(413).send('Fichier trop volumineux (10 Mo au maximum).');
      return;
    }
  }
  next();
});

app.use(
  createRequestHandler({
    build,
    getLoadContext: (request, response) => ({ nonce: response.locals.nonce, clientIp: request.ip }),
  }),
);

const port = Number(process.env.PORT ?? 3001);
app.listen(port, () => console.log(`Site carrière : http://localhost:${port}`));
