export class AppError extends Error {
  public readonly statusCode: number;
  public readonly code: string;
  public readonly details?: unknown;

  constructor(statusCode: number, code: string, message: string, details?: unknown) {
    super(message);
    this.statusCode = statusCode;
    this.code = code;
    this.details = details;
  }
}

export class BadRequestError extends AppError {
  constructor(message: string, details?: unknown) {
    super(400, 'BAD_REQUEST', message, details);
  }
}

export class UnauthorizedError extends AppError {
  constructor(message = 'Authentication required or session expired.') {
    super(401, 'UNAUTHORIZED', message);
  }
}

export class ForbiddenError extends AppError {
  constructor(message = 'You do not have permission to perform this action.') {
    super(403, 'FORBIDDEN', message);
  }
}

export class NotFoundError extends AppError {
  constructor(message = 'Resource not found.') {
    super(404, 'NOT_FOUND', message);
  }
}

export class ConflictError extends AppError {
  constructor(message: string) {
    super(409, 'CONFLICT', message);
  }
}

export class EmailNotVerifiedError extends AppError {
  constructor(email: string) {
    super(
      403,
      'EMAIL_NOT_VERIFIED',
      `Please enter the 7-digit verification code sent to ${email} before signing in.`,
      { email }
    );
  }
}

export class ServiceUnavailableError extends AppError {
  constructor(code: string, message: string) {
    super(503, code, message);
  }
}

export class TooManyRequestsError extends AppError {
  public readonly retryAfterSeconds: number;

  constructor(message = 'Too many requests. Please try again shortly.', retryAfterSeconds = 60) {
    super(429, 'RATE_LIMIT_EXCEEDED', message, { retryAfterSeconds });
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

export class LockedError extends AppError {
  public readonly retryAfterSeconds: number;
  public readonly blockedUntilMs: number;

  constructor(
    message: string,
    retryAfterSeconds: number,
    blockedUntilMs: number
  ) {
    super(423, 'TEMPORARILY_LOCKED', message, { retryAfterSeconds, blockedUntilMs });
    this.retryAfterSeconds = retryAfterSeconds;
    this.blockedUntilMs = blockedUntilMs;
  }
}

export class HttpsRequiredError extends AppError {
  constructor(message = 'HTTPS transport is strictly required for all ROYALMONEY communications.') {
    super(426, 'HTTPS_REQUIRED', message);
  }
}

export class AdminClearanceRequiredError extends AppError {
  constructor(
    message = 'Admin security clearance required. Verify the rotating 100-character master password.'
  ) {
    super(403, 'ADMIN_CLEARANCE_REQUIRED', message);
  }
}

