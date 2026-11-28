import crypto from 'node:crypto';
import 'dotenv/config';
import { z } from 'zod';

const booleanString = z
  .union([z.boolean(), z.enum(['true', 'false'])])
  .transform((v) => (typeof v === 'boolean' ? v : v === 'true'));

const envSchema = z.object({
  NODE_ENV: z.enum(['development', 'test', 'production']).default('development'),
  PORT: z.coerce.number().int().positive().default(8080),
  DATABASE_PATH: z.string().min(1).default('./data/royalmoney.db'),
  JWT_SECRET: z.string().min(16).optional(),
  JWT_ISSUER: z.string().min(1).default('royalmoney-api'),
  BCRYPT_ROUNDS: z.coerce.number().int().min(4).max(15).default(12),
  CORS_ORIGIN: z.string().default('https://royalmoney.app'),
  REQUIRE_HTTPS: booleanString.optional(),
  MASTER_PASSWORD_ROTATION_MS: z.coerce.number().int().min(1000).max(60000).default(10000),
  MASTER_SECURITY_HMAC_SECRET: z.string().min(32).optional(),
  ADMIN_CLEARANCE_TTL_SECONDS: z.coerce.number().int().min(60).max(3600).default(900),
  FIREBASE_PROJECT_ID: z.string().min(1).default('gen-lang-client-0730921923'),
  FIRESTORE_DATABASE_ID: z
    .string()
    .min(1)
    .default('ai-studio-android-royalmon-2b3e3233-9a35-465e-a5a3-a03366c42bc8'),
  FIREBASE_SERVICE_ACCOUNT_JSON: z.string().optional(),
  TLS_KEY_PATH: z.string().optional(),
  TLS_CERT_PATH: z.string().optional(),
  SMTP_HOST: z.string().min(1).default('smtp.gmail.com'),
  SMTP_PORT: z.coerce.number().int().positive().default(465),
  SMTP_SECURE: booleanString.default(true),
  SMTP_USER: z.string().optional(),
  SMTP_PASS: z.string().optional(),
  SMTP_FROM: z.string().optional(),
});

const parsed = envSchema.parse(process.env);

if (parsed.NODE_ENV === 'production' && (!parsed.JWT_SECRET || parsed.JWT_SECRET.length < 32)) {
  throw new Error('JWT_SECRET must be set to at least 32 characters in production.');
}

// Volatile CSPRNG fallback when MASTER_SECURITY_HMAC_SECRET is not provided in env
const runtimeHmacSecret =
  parsed.MASTER_SECURITY_HMAC_SECRET ?? crypto.randomBytes(32).toString('hex');

export const env = {
  ...parsed,
  REQUIRE_HTTPS: parsed.REQUIRE_HTTPS ?? parsed.NODE_ENV === 'production',
  JWT_SECRET:
    parsed.JWT_SECRET ?? 'royalmoney-dev-jwt-secret-change-before-production-2026',
  MASTER_SECURITY_HMAC_SECRET: runtimeHmacSecret,
};
