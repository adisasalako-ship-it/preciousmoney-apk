import cors from 'cors';
import express, { type NextFunction, type Request, type Response } from 'express';
import helmet from 'helmet';
import { env } from './config/env.js';
import type { DatabaseContext } from './db/index.js';
import { BetterSqliteLedgerRepository } from './repositories/ledger.repository.js';
import { BetterSqliteSecurityRepository } from './repositories/security.repository.js';
import { requireHttps } from './middleware/security.middleware.js';
import { createAdminRouter } from './routes/admin.routes.js';
import { createAuthRouter } from './routes/auth.routes.js';
import { createContributionsRouter } from './routes/contributions.routes.js';
import { createPaymentsRouter } from './routes/payments.routes.js';
import { createTransactionsRouter } from './routes/transactions.routes.js';
import { AuthService } from './services/auth.service.js';
import type { EmailSender } from './services/email.service.js';
import {
  FirebaseAdminTokenVerifier,
  type FirebaseIdTokenVerifier,
} from './services/firebaseAuth.service.js';
import {
  MasterSecurityService,
  type MasterSecurityServiceOptions,
} from './services/masterSecurity.service.js';
import { AppError, LockedError, TooManyRequestsError } from './utils/errors.js';

export interface CreateAppOptions {
  requireHttps?: boolean;
  masterSecurityOptions?: MasterSecurityServiceOptions;
  firebaseVerifier?: FirebaseIdTokenVerifier;
}

export function createApp(
  dbContext: DatabaseContext,
  emailSender?: EmailSender,
  options: CreateAppOptions = {}
) {
  const app = express();
  app.set('trust proxy', 1);

  const firebaseVerifier = options.firebaseVerifier ?? new FirebaseAdminTokenVerifier();
  const authService = new AuthService(
    dbContext.sqlite,
    dbContext.db,
    emailSender,
    undefined,
    firebaseVerifier
  );
  const securityRepo = new BetterSqliteSecurityRepository(dbContext.sqlite);
  const ledgerRepo = new BetterSqliteLedgerRepository(dbContext.sqlite);
  const masterSecurityService = new MasterSecurityService(
    securityRepo,
    options.masterSecurityOptions
  );

  const strictHttps = options.requireHttps ?? env.REQUIRE_HTTPS;

  app.use(
    helmet({
      hsts: {
        maxAge: 31536000,
        includeSubDomains: true,
        preload: true,
      },
      noSniff: true,
      frameguard: { action: 'deny' },
    })
  );

  const allowedOrigins = env.CORS_ORIGIN.split(',')
    .map((o) => o.trim())
    .filter((o) => o.length > 0 && o !== '*');

  app.use(
    cors({
      origin: allowedOrigins.length > 0 ? allowedOrigins : false,
      credentials: false,
      allowedHeaders: ['Content-Type', 'Authorization', 'X-Admin-Security-Token'],
    })
  );
  app.use(express.json({ limit: '1mb' }));

  app.get('/health', (_req: Request, res: Response) => {
    res.status(200).json({
      success: true,
      service: 'royalmoney-api',
      database: 'sqlite',
      firebaseProjectId: env.FIREBASE_PROJECT_ID,
      httpsRequired: strictHttps,
      status: 'ok',
    });
  });

  app.use('/api', requireHttps(strictHttps, securityRepo));
  app.use('/api/auth', createAuthRouter(authService, securityRepo, masterSecurityService));
  app.use(
    '/api/admin',
    createAdminRouter({
      authService,
      masterSecurityService,
      securityRepo,
    })
  );
  app.use(
    '/api/contributions',
    createContributionsRouter({
      authService,
      ledgerRepo,
      securityRepo,
      masterSecurityService,
    })
  );
  app.use(
    '/api/payments',
    createPaymentsRouter({
      authService,
      ledgerRepo,
      securityRepo,
      masterSecurityService,
    })
  );
  app.use(
    '/api/transactions',
    createTransactionsRouter({
      authService,
      ledgerRepo,
      securityRepo,
      masterSecurityService,
    })
  );

  app.use((_req: Request, res: Response) => {
    res.status(404).json({
      success: false,
      error: {
        code: 'ROUTE_NOT_FOUND',
        message: 'Requested endpoint does not exist.',
      },
    });
  });

  app.use((err: unknown, _req: Request, res: Response, _next: NextFunction) => {
    if (err instanceof TooManyRequestsError || err instanceof LockedError) {
      res.setHeader('Retry-After', String(err.retryAfterSeconds));
    }

    if (err instanceof AppError) {
      res.status(err.statusCode).json({
        success: false,
        error: {
          code: err.code,
          message: err.message,
          ...(err.details ? { details: err.details } : {}),
        },
      });
      return;
    }

    if (err instanceof SyntaxError && 'body' in err) {
      res.status(400).json({
        success: false,
        error: {
          code: 'INVALID_JSON',
          message: 'Malformed JSON request body.',
        },
      });
      return;
    }

    console.error('[ROYALMONEY API Error]', err);
    res.status(500).json({
      success: false,
      error: {
        code: 'INTERNAL_SERVER_ERROR',
        message: 'An unexpected server error occurred.',
      },
    });
  });

  const stop = () => {
    masterSecurityService.stop();
  };

  return { app, authService, masterSecurityService, securityRepo, ledgerRepo, stop };
}
