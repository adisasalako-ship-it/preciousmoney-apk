import fs from 'node:fs';
import http from 'node:http';
import https from 'node:https';
import { env } from './config/env.js';
import { createDatabase } from './db/index.js';
import { ensureAdminAccount } from './db/seed.js';
import { createApp } from './app.js';

const dbContext = createDatabase(env.DATABASE_PATH);
await ensureAdminAccount(dbContext);
const { app, stop } = createApp(dbContext);

const hasTlsCerts =
  Boolean(env.TLS_KEY_PATH && env.TLS_CERT_PATH) &&
  fs.existsSync(env.TLS_KEY_PATH!) &&
  fs.existsSync(env.TLS_CERT_PATH!);

const server = hasTlsCerts
  ? https.createServer(
      {
        key: fs.readFileSync(env.TLS_KEY_PATH!),
        cert: fs.readFileSync(env.TLS_CERT_PATH!),
        minVersion: 'TLSv1.2',
      },
      app
    )
  : http.createServer(app);

server.listen(env.PORT, '0.0.0.0', () => {
  const scheme = hasTlsCerts ? 'https' : 'http';
  console.log(
    `ROYALMONEY API listening on ${scheme}://0.0.0.0:${env.PORT} (Firebase project: ${env.FIREBASE_PROJECT_ID})`
  );
});

function shutdown(signal: string) {
  console.log(`Received ${signal}, stopping master rotation and closing SQLite connection...`);
  stop();
  server.close(() => {
    dbContext.sqlite.close();
    process.exit(0);
  });
}

process.on('SIGINT', () => shutdown('SIGINT'));
process.on('SIGTERM', () => shutdown('SIGTERM'));
