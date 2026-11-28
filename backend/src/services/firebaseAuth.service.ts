import { applicationDefault, cert, getApp, getApps, initializeApp, type App } from 'firebase-admin/app';
import { getAuth, type DecodedIdToken } from 'firebase-admin/auth';
import { env } from '../config/env.js';
import { ServiceUnavailableError, UnauthorizedError } from '../utils/errors.js';

export interface FirebaseVerifiedIdentity {
  uid: string;
  email: string | null;
  emailVerified: boolean;
  phoneNumber: string | null;
  name: string | null;
  signInProvider: string | null;
}

export interface FirebaseIdTokenVerifier {
  verifyIdToken(idToken: string): Promise<FirebaseVerifiedIdentity>;
}

/**
 * Verifies Firebase Authentication ID tokens against the configured ROYALMONEY Firebase project
 * (`gen-lang-client-0730921923`) using Google Application Default Credentials on Cloud Run
 * or an explicit service account credential JSON.
 */
export class FirebaseAdminTokenVerifier implements FirebaseIdTokenVerifier {
  private firebaseApp: App | null = null;

  constructor(private readonly projectId: string = env.FIREBASE_PROJECT_ID) {}

  private getOrInitializeApp(): App {
    if (this.firebaseApp) return this.firebaseApp;
    const existing = getApps();
    if (existing.length > 0) {
      this.firebaseApp = getApp();
      return this.firebaseApp;
    }

    const saJson = env.FIREBASE_SERVICE_ACCOUNT_JSON?.trim();
    if (saJson) {
      let parsed: Record<string, string>;
      try {
        parsed = JSON.parse(saJson) as Record<string, string>;
      } catch {
        throw new ServiceUnavailableError(
          'FIREBASE_CONFIG_INVALID',
          'FIREBASE_SERVICE_ACCOUNT_JSON is not valid JSON.'
        );
      }
      this.firebaseApp = initializeApp({
        credential: cert(parsed),
        projectId: this.projectId,
      });
      return this.firebaseApp;
    }

    // Cloud Run / GCE runtime automatically supplies Application Default Credentials
    this.firebaseApp = initializeApp({
      credential: applicationDefault(),
      projectId: this.projectId,
    });
    return this.firebaseApp;
  }

  async verifyIdToken(idToken: string): Promise<FirebaseVerifiedIdentity> {
    const cleanToken = idToken.trim();
    if (!cleanToken) {
      throw new UnauthorizedError('Firebase ID token is required.');
    }

    let app: App;
    try {
      app = this.getOrInitializeApp();
    } catch (err) {
      if (err instanceof ServiceUnavailableError) throw err;
      throw new ServiceUnavailableError(
        'FIREBASE_ADMIN_UNAVAILABLE',
        'Firebase Admin SDK credentials are not available on this host.'
      );
    }

    let decoded: DecodedIdToken;
    try {
      decoded = await getAuth(app).verifyIdToken(cleanToken, true);
    } catch (err: unknown) {
      const code =
        typeof err === 'object' && err !== null && 'code' in err
          ? String((err as { code?: unknown }).code)
          : '';
      if (code.includes('credential') || code.includes('app/invalid-credential')) {
        throw new ServiceUnavailableError(
          'FIREBASE_ADMIN_UNAVAILABLE',
          'Unable to verify Firebase credentials in the current runtime.'
        );
      }
      throw new UnauthorizedError('Invalid, expired, or revoked Firebase Authentication token.');
    }

    const expectedIssuer = `https://securetoken.google.com/${this.projectId}`;
    if (decoded.aud !== this.projectId || decoded.iss !== expectedIssuer) {
      throw new UnauthorizedError(
        `Firebase token does not belong to ROYALMONEY Firebase project (${this.projectId}).`
      );
    }

    return {
      uid: decoded.uid,
      email: typeof decoded.email === 'string' ? decoded.email.trim().toLowerCase() : null,
      emailVerified: Boolean(decoded.email_verified),
      phoneNumber: typeof decoded.phone_number === 'string' ? decoded.phone_number.trim() : null,
      name: typeof decoded.name === 'string' ? decoded.name.trim() : null,
      signInProvider: decoded.firebase?.sign_in_provider ?? null,
    };
  }
}
