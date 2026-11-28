import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import type Database from 'better-sqlite3';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

export function runMigrations(sqlite: Database.Database): void {
  sqlite.pragma('foreign_keys = ON');
  sqlite.pragma('journal_mode = WAL');
  sqlite.pragma('synchronous = NORMAL');

  sqlite.exec(`
    CREATE TABLE IF NOT EXISTS _migrations (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      filename TEXT NOT NULL UNIQUE,
      applied_at TEXT NOT NULL DEFAULT (CURRENT_TIMESTAMP)
    );
  `);

  const migrationsDir = path.join(__dirname, 'migrations');
  if (!fs.existsSync(migrationsDir)) return;

  const files = fs
    .readdirSync(migrationsDir)
    .filter((f) => f.endsWith('.sql'))
    .sort();

  const appliedStmt = sqlite.prepare('SELECT 1 FROM _migrations WHERE filename = ?');
  const insertStmt = sqlite.prepare('INSERT INTO _migrations (filename) VALUES (?)');

  for (const file of files) {
    const alreadyApplied = appliedStmt.get(file);
    if (alreadyApplied) continue;

    const sqlText = fs.readFileSync(path.join(migrationsDir, file), 'utf8');
    const applyMigration = sqlite.transaction(() => {
      sqlite.exec(sqlText);
      insertStmt.run(file);
    });
    applyMigration();
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === __filename) {
  const { createDatabase } = await import('./index.js');
  const ctx = createDatabase();
  ctx.sqlite.close();
  console.log('ROYALMONEY SQLite migrations applied successfully.');
}
