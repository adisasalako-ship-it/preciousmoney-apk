import { z } from 'zod';

const strongPasswordSchema = z
  .string()
  .min(8, 'Password must be at least 8 characters long.')
  .max(128, 'Password must not exceed 128 characters.')
  .regex(/[A-Z]/, 'Password must include at least one uppercase letter.')
  .regex(/[a-z]/, 'Password must include at least one lowercase letter.')
  .regex(/[0-9]/, 'Password must include at least one number.');

export function normalizePhone(raw: string): string {
  return raw.trim().replace(/[\s()-]/g, '');
}

export const registerSchema = z.preprocess(
  (input) => {
    if (!input || typeof input !== 'object') return input;
    const raw = input as Record<string, unknown>;
    return {
      fullName: raw.fullName ?? raw.full_name,
      phone: raw.phone ?? raw.phone_number ?? raw.phoneNumber,
      email: raw.email ?? raw.email_address,
      password: raw.password,
      confirmPassword: raw.confirmPassword ?? raw.confirm_password,
    };
  },
  z
    .object({
      fullName: z
        .string()
        .trim()
        .min(2, 'Full name must be at least 2 characters.')
        .max(120, 'Full name is too long.'),
      phone: z
        .string()
        .trim()
        .transform(normalizePhone)
        .refine((val) => /^\+?[0-9]{7,16}$/.test(val), {
          message: 'Please enter a valid phone number.',
        }),
      email: z
        .string()
        .trim()
        .toLowerCase()
        .email('Please enter a valid email address.'),
      password: strongPasswordSchema,
      confirmPassword: z.string().min(1, 'Please confirm your password.'),
    })
    .refine((data) => data.password === data.confirmPassword, {
      message: 'Passwords do not match.',
      path: ['confirmPassword'],
    })
);

export const loginSchema = z.preprocess(
  (input) => {
    if (!input || typeof input !== 'object') return input;
    const raw = input as Record<string, unknown>;
    return {
      identifier: raw.identifier ?? raw.email ?? raw.phone ?? raw.phone_number,
      password: raw.password,
      rememberMe: raw.rememberMe ?? raw.remember_me ?? false,
    };
  },
  z.object({
    identifier: z
      .string()
      .trim()
      .min(3, 'Please provide your email address or phone number.'),
    password: z.string().min(1, 'Password is required.'),
    rememberMe: z.boolean().default(false),
  })
);

export const verifyEmailSchema = z.preprocess(
  (input) => {
    if (!input || typeof input !== 'object') return input;
    const raw = input as Record<string, unknown>;
    return {
      email: raw.email ?? raw.email_address,
      code: raw.code ?? raw.verificationCode ?? raw.verification_code,
    };
  },
  z.object({
    email: z.string().trim().toLowerCase().email('Please enter a valid email address.'),
    code: z
      .string()
      .trim()
      .regex(/^\d{7}$/, 'Verification code must be exactly 7 digits.'),
  })
);

export const resendVerificationSchema = z.preprocess(
  (input) => {
    if (!input || typeof input !== 'object') return input;
    const raw = input as Record<string, unknown>;
    return {
      email: raw.email ?? raw.email_address,
    };
  },
  z.object({
    email: z.string().trim().toLowerCase().email('Please enter a valid email address.'),
  })
);

export type RegisterInput = z.infer<typeof registerSchema>;
export type LoginInput = z.infer<typeof loginSchema>;
export type VerifyEmailInput = z.infer<typeof verifyEmailSchema>;
export type ResendVerificationInput = z.infer<typeof resendVerificationSchema>;

