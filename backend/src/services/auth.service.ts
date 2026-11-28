import crypto from 'node:crypto';
import bcrypt from 'bcrypt';
import jwt, { type JwtPayload } from 'jsonwebtoken';
import type Database from 'better-sqlite3';
import { env } from '../config/env.js';
import type { AppDatabase } from '../db/index.js';
import {
  BetterSqliteAuthRepository,
  type SafeUserWithWallet,
} from '../repositories/auth.repository.js';
import {
  BadRequestError,
  ConflictError,
  EmailNotVerifiedError,
  ForbiddenError,
  NotFoundError,
  UnauthorizedError,
} from '../utils/errors.js';
import type {
  LoginInput,
  RegisterInput,
  ResendVerificationInput,
  VerifyEmailInput,
} from '../validators/auth.validators.js';
import { normalizePhone } from '../validators/auth.validators.js';
import type {
  AdminLoginInput,
  FirebaseVerifyInput,
} from '../validators/ledger.validators.js';
import { type EmailSender, NodemailerGmailSender } from './email.service.js';
import {
  FirebaseAdminTokenVerifier,
  type FirebaseIdTokenVerifier,
  type FirebaseVerifiedIdentity,
} from './firebaseAuth.service.js';

const EMAIL_CODE_TTL_MS = 15 * 60 * 1000;
const MAX_VERIFICATION_ATTEMPTS = 5;

export interface AuthTokenClaims extends JwtPayload {
  sub: string;
  userId: number;
  memberId: string;
  role: 'member' | 'admin';
  jti: string;
  exp: number;
}

export type SafeUserProfile = SafeUserWithWallet;

export interface AuthSessionResponse {
  token: string;
  tokenType: 'Bearer';
  expiresInSeconds: number;
  user: SafeUserProfile;
}

export interface RegisterPendingResponse {
  requiresEmailVerification: true;
  email: string;
  memberId: string;
  expiresInSeconds: number;
}

export class AuthService {
  private readonly repository: BetterSqliteAuthRepository;

  constructor(
    sqlite: Database.Database,
    _db: AppDatabase,
    private readonly emailSender: EmailSender = new NodemailerGmailSender(),
    repository?: BetterSqliteAuthRepository,
    private readonly firebaseVerifier: FirebaseIdTokenVerifier = new FirebaseAdminTokenVerifier()
  ) {
    this.repository = repository ?? new BetterSqliteAuthRepository(sqlite);
  }

  async hashPassword(plainPassword: string): Promise<string> {
    return bcrypt.hash(plainPassword, env.BCRYPT_ROUNDS);
  }

  async verifyPassword(plainPassword: string, passwordHash: string): Promise<boolean> {
    return bcrypt.compare(plainPassword, passwordHash);
  }

  private generateSevenDigitCode(): string {
    return String(crypto.randomInt(1_000_000, 10_000_000));
  }

  signAuthToken(params: {
    userId: number;
    memberId: string;
    role: 'member' | 'admin';
    rememberMe: boolean;
  }): { token: string; expiresInSeconds: number; jti: string } {
    const expiresInSeconds = params.rememberMe ? 30 * 24 * 60 * 60 : 24 * 60 * 60;
    const jti = crypto.randomUUID();

    const token = jwt.sign(
      {
        userId: params.userId,
        memberId: params.memberId,
        role: params.role,
      },
      env.JWT_SECRET,
      {
        algorithm: 'HS256',
        issuer: env.JWT_ISSUER,
        subject: String(params.userId),
        jwtid: jti,
        expiresIn: expiresInSeconds,
      }
    );

    return { token, expiresInSeconds, jti };
  }

  verifyAuthToken(token: string): AuthTokenClaims {
    try {
      const decoded = jwt.verify(token, env.JWT_SECRET, {
        algorithms: ['HS256'],
        issuer: env.JWT_ISSUER,
      }) as AuthTokenClaims;

      if (!decoded || typeof decoded.userId !== 'number' || !decoded.jti || !decoded.exp) {
        throw new UnauthorizedError('Invalid authentication token payload.');
      }
      return decoded;
    } catch (err) {
      if (err instanceof UnauthorizedError) throw err;
      throw new UnauthorizedError('Invalid or expired authentication token.');
    }
  }

  private generateMemberId(): string {
    const randomPart = crypto.randomBytes(3).toString('hex').toUpperCase();
    return `RM-${randomPart}`;
  }

  async registerMember(input: RegisterInput): Promise<RegisterPendingResponse> {
    const existingByEmail = this.repository.findUserByEmail(input.email);
    if (existingByEmail) {
      throw new ConflictError('An account with this email address already exists.');
    }
    const existingByPhone = this.repository.findUserByPhone(input.phone);
    if (existingByPhone) {
      throw new ConflictError('An account with this phone number already exists.');
    }

    const passwordHash = await this.hashPassword(input.password);
    const verificationCode = this.generateSevenDigitCode();
    const codeHash = await this.hashPassword(verificationCode);
    const memberId = this.generateMemberId();
    const expiresAt = Date.now() + EMAIL_CODE_TTL_MS;

    // Deliver the 7-digit verification code before committing the new account
    await this.emailSender.sendVerificationCode({
      to: input.email,
      fullName: input.fullName,
      code: verificationCode,
    });

    const { user: insertedUser } = this.repository.createMemberWithVerification({
      memberId,
      fullName: input.fullName,
      email: input.email,
      phone: input.phone,
      passwordHash,
      codeHash,
      expiresAt,
    });

    return {
      requiresEmailVerification: true,
      email: insertedUser.email,
      memberId: insertedUser.memberId,
      expiresInSeconds: EMAIL_CODE_TTL_MS / 1000,
    };
  }

  async verifyEmail(input: VerifyEmailInput): Promise<AuthSessionResponse> {
    const user = this.repository.findUserByEmail(input.email);
    if (!user) {
      throw new NotFoundError('No account found for this email address.');
    }
    if (user.emailVerified) {
      throw new BadRequestError('This email address is already verified. Please sign in.');
    }
    if (user.status !== 'active') {
      throw new ForbiddenError(`Your account is currently ${user.status}. Please contact an administrator.`);
    }

    const codeRow = this.repository.findLatestActiveVerificationCode(input.email);
    if (!codeRow) {
      throw new BadRequestError('No active 7-digit verification code found. Request a new code.');
    }

    const nowMs = Date.now();
    if (nowMs > codeRow.expiresAt) {
      throw new BadRequestError('This 7-digit verification code has expired. Request a new code.');
    }
    if (codeRow.attempts >= MAX_VERIFICATION_ATTEMPTS) {
      throw new BadRequestError('Maximum verification attempts exceeded. Request a new 7-digit code.');
    }

    const validCode = await this.verifyPassword(input.code, codeRow.codeHash);
    if (!validCode) {
      this.repository.incrementVerificationAttempts(codeRow.id);
      const remaining = Math.max(0, MAX_VERIFICATION_ATTEMPTS - (codeRow.attempts + 1));
      throw new UnauthorizedError(
        remaining > 0
          ? `Invalid 7-digit verification code. ${remaining} attempt(s) remaining.`
          : 'Invalid 7-digit verification code. Maximum attempts reached — request a new code.'
      );
    }

    const { user: updatedUser, wallet } = this.repository.completeEmailVerification(user.id, nowMs);
    const { token, expiresInSeconds } = this.signAuthToken({
      userId: updatedUser.id,
      memberId: updatedUser.memberId,
      role: updatedUser.role,
      rememberMe: true,
    });

    return {
      token,
      tokenType: 'Bearer',
      expiresInSeconds,
      user: this.repository.toSafeUserProfile(updatedUser, wallet),
    };
  }

  async resendVerificationCode(
    input: ResendVerificationInput
  ): Promise<{ email: string; expiresInSeconds: number }> {
    const user = this.repository.findUserByEmail(input.email);
    if (!user) {
      throw new NotFoundError('No account found for this email address.');
    }
    if (user.emailVerified) {
      throw new BadRequestError('This email address is already verified. Please sign in.');
    }
    if (user.status !== 'active') {
      throw new ForbiddenError(`Your account is currently ${user.status}. Please contact an administrator.`);
    }

    const code = this.generateSevenDigitCode();
    const codeHash = await this.hashPassword(code);
    const nowMs = Date.now();
    const expiresAt = nowMs + EMAIL_CODE_TTL_MS;

    await this.emailSender.sendVerificationCode({
      to: user.email,
      fullName: user.fullName,
      code,
    });

    this.repository.rotateVerificationCode({
      userId: user.id,
      email: user.email,
      codeHash,
      expiresAt,
      nowMs,
    });

    return {
      email: user.email,
      expiresInSeconds: EMAIL_CODE_TTL_MS / 1000,
    };
  }

  async login(input: LoginInput): Promise<AuthSessionResponse> {
    const rawIdentifier = input.identifier.trim();
    const isEmail = rawIdentifier.includes('@');
    const normalizedEmail = rawIdentifier.toLowerCase();
    const normalizedPhone = normalizePhone(rawIdentifier);

    const user = isEmail
      ? this.repository.findUserByEmail(normalizedEmail)
      : this.repository.findUserByEmailOrPhone(normalizedEmail, normalizedPhone);

    if (!user) {
      throw new UnauthorizedError('Invalid credentials. Please check your email/phone and password.');
    }

    const passwordValid = await this.verifyPassword(input.password, user.passwordHash);
    if (!passwordValid) {
      throw new UnauthorizedError('Invalid credentials. Please check your email/phone and password.');
    }

    if (!user.emailVerified) {
      throw new EmailNotVerifiedError(user.email);
    }

    if (user.status !== 'active') {
      throw new ForbiddenError(`Your account is currently ${user.status}. Please contact an administrator.`);
    }

    const wallet = this.repository.getOrCreateWallet(user.id);

    const { token, expiresInSeconds } = this.signAuthToken({
      userId: user.id,
      memberId: user.memberId,
      role: user.role,
      rememberMe: input.rememberMe,
    });

    return {
      token,
      tokenType: 'Bearer',
      expiresInSeconds,
      user: this.repository.toSafeUserProfile(user, wallet),
    };
  }

  logout(claims: AuthTokenClaims): void {
    const nowEpoch = Math.floor(Date.now() / 1000);
    this.repository.revokeToken(claims.jti, claims.userId, claims.exp, nowEpoch);
  }

  isTokenRevoked(jti: string): boolean {
    return this.repository.isTokenRevoked(jti);
  }

  getAuthenticatedProfile(userId: number): SafeUserProfile {
    const user = this.repository.findUserById(userId);
    if (!user) {
      throw new UnauthorizedError('User account no longer exists.');
    }
    if (!user.emailVerified) {
      throw new EmailNotVerifiedError(user.email);
    }
    if (user.status !== 'active') {
      throw new ForbiddenError(`Account is ${user.status}.`);
    }

    const wallet = this.repository.getOrCreateWallet(user.id);
    return this.repository.toSafeUserProfile(user, wallet);
  }

  async verifyFirebaseTokenSession(input: FirebaseVerifyInput): Promise<{
    token: string;
    tokenType: 'Bearer';
    expiresInSeconds: number;
    firebase: FirebaseVerifiedIdentity;
    user: SafeUserProfile;
  }> {
    const firebaseIdentity = await this.firebaseVerifier.verifyIdToken(input.idToken);

    let user = this.repository.findUserByFirebaseUid(firebaseIdentity.uid);
    if (!user && firebaseIdentity.email) {
      user = this.repository.findUserByEmail(firebaseIdentity.email);
    }
    if (!user && (firebaseIdentity.phoneNumber || input.phone)) {
      const candidatePhone = normalizePhone(firebaseIdentity.phoneNumber ?? input.phone ?? '');
      if (candidatePhone) {
        user = this.repository.findUserByPhone(candidatePhone);
      }
    }

    if (user) {
      if (user.status !== 'active') {
        throw new ForbiddenError(`Your account is currently ${user.status}. Please contact an administrator.`);
      }
      user = this.repository.linkFirebaseIdentity(
        user.id,
        firebaseIdentity.uid,
        firebaseIdentity.emailVerified
      );
      const wallet = this.repository.getOrCreateWallet(user.id);
      const { token, expiresInSeconds } = this.signAuthToken({
        userId: user.id,
        memberId: user.memberId,
        role: user.role,
        rememberMe: input.rememberMe,
      });
      return {
        token,
        tokenType: 'Bearer',
        expiresInSeconds,
        firebase: firebaseIdentity,
        user: this.repository.toSafeUserProfile(user, wallet),
      };
    }

    // Provision a new member record atomically for first-time Firebase Auth sign-in
    const memberId = this.generateMemberId();
    const fallbackEmail =
      firebaseIdentity.email ?? `fb-${firebaseIdentity.uid.toLowerCase()}@firebase.royalmoney.local`;
    const fallbackPhone =
      normalizePhone(firebaseIdentity.phoneNumber ?? input.phone ?? '') ||
      `fb-${firebaseIdentity.uid.slice(0, 14)}`;
    const displayName =
      input.fullName?.trim() ||
      firebaseIdentity.name?.trim() ||
      fallbackEmail.split('@')[0] ||
      'PRECIOUSMONEY Member';
    const unguessableHash = await this.hashPassword(crypto.randomBytes(24).toString('hex'));

    const created = this.repository.provisionMemberFromFirebase({
      firebaseUid: firebaseIdentity.uid,
      memberId,
      fullName: displayName,
      email: fallbackEmail,
      phone: fallbackPhone,
      passwordHash: unguessableHash,
      emailVerified: firebaseIdentity.emailVerified || Boolean(firebaseIdentity.phoneNumber),
      desiredDailyAmountKobo: input.desiredDailyAmountKobo ?? 100_000,
    });

    const { token, expiresInSeconds } = this.signAuthToken({
      userId: created.user.id,
      memberId: created.user.memberId,
      role: created.user.role,
      rememberMe: input.rememberMe,
    });

    return {
      token,
      tokenType: 'Bearer',
      expiresInSeconds,
      firebase: firebaseIdentity,
      user: this.repository.toSafeUserProfile(created.user, created.wallet),
    };
  }

  async verifyRawFirebaseIdToken(idToken: string): Promise<FirebaseVerifiedIdentity> {
    return this.firebaseVerifier.verifyIdToken(idToken);
  }

  async authenticateAdmin(input: AdminLoginInput): Promise<AuthSessionResponse> {
    if (input.firebaseIdToken) {
      const fbSession = await this.verifyFirebaseTokenSession({
        idToken: input.firebaseIdToken,
        rememberMe: input.rememberMe,
      });
      if (fbSession.user.role !== 'admin') {
        throw new ForbiddenError('Administrator privileges are required for admin authentication.');
      }
      return {
        token: fbSession.token,
        tokenType: 'Bearer',
        expiresInSeconds: fbSession.expiresInSeconds,
        user: fbSession.user,
      };
    }

    const session = await this.login({
      identifier: input.identifier!,
      password: input.password!,
      rememberMe: input.rememberMe,
    });
    if (session.user.role !== 'admin') {
      throw new ForbiddenError('Administrator privileges are required for admin authentication.');
    }
    return session;
  }
}
