import { z } from 'zod';
import { normalizePhone } from './auth.validators.js';

export const MIN_CONTRIBUTION_KOBO = 100_000; // ₦1,000.00 minimum daily contribution

export const firebaseVerifySchema = z.preprocess(
  (input) => {
    if (!input || typeof input !== 'object') return input;
    const raw = input as Record<string, unknown>;
    return {
      idToken: raw.idToken ?? raw.firebaseIdToken ?? raw.firebase_id_token ?? raw.token,
      fullName: raw.fullName ?? raw.full_name,
      phone: raw.phone ?? raw.phoneNumber ?? raw.phone_number,
      desiredDailyAmountKobo: raw.desiredDailyAmountKobo ?? raw.desired_daily_amount_kobo,
      rememberMe: raw.rememberMe ?? raw.remember_me ?? true,
    };
  },
  z.object({
    idToken: z.string().trim().min(20, 'Valid Firebase ID token is required.'),
    fullName: z.string().trim().min(2).max(120).optional(),
    phone: z
      .string()
      .trim()
      .transform(normalizePhone)
      .refine((v) => /^\+?[0-9]{7,16}$/.test(v), 'Invalid phone number.')
      .optional(),
    desiredDailyAmountKobo: z.coerce
      .number()
      .int()
      .min(MIN_CONTRIBUTION_KOBO, 'Minimum daily contribution amount is ₦1,000.00 (100000 kobo).')
      .optional(),
    rememberMe: z.boolean().default(true),
  })
);

export const adminLoginSchema = z.preprocess(
  (input) => {
    if (!input || typeof input !== 'object') return input;
    const raw = input as Record<string, unknown>;
    return {
      identifier: raw.identifier ?? raw.email ?? raw.phone,
      password: raw.password ?? raw.pin,
      firebaseIdToken: raw.firebaseIdToken ?? raw.idToken ?? raw.firebase_id_token,
      rememberMe: raw.rememberMe ?? raw.remember_me ?? false,
    };
  },
  z
    .object({
      identifier: z.string().trim().min(3).optional(),
      password: z.string().min(1).optional(),
      firebaseIdToken: z.string().trim().min(20).optional(),
      rememberMe: z.boolean().default(false),
    })
    .refine(
      (data) => Boolean(data.firebaseIdToken) || (Boolean(data.identifier) && Boolean(data.password)),
      {
        message: 'Provide either administrator credentials (identifier + password) or firebaseIdToken.',
      }
    )
);

export const createContributionSchema = z.preprocess(
  (input) => {
    if (!input || typeof input !== 'object') return input;
    const raw = input as Record<string, unknown>;
    return {
      programmeId: raw.programmeId ?? raw.programme_id ?? 1,
      amountKobo: raw.amountKobo ?? raw.amount_kobo ?? raw.amount,
      contributionDate: raw.contributionDate ?? raw.contribution_date ?? raw.transferDate,
      transferReference: raw.transferReference ?? raw.transfer_reference ?? raw.reference,
      transferBankName: raw.transferBankName ?? raw.transfer_bank_name ?? 'Bank Transfer',
      receiptImage: raw.receiptImage ?? raw.receipt_image ?? raw.receiptPath ?? 'receipt://uploaded',
    };
  },
  z.object({
    programmeId: z.coerce.number().int().positive(),
    amountKobo: z.coerce
      .number()
      .int()
      .min(MIN_CONTRIBUTION_KOBO, 'Minimum daily contribution amount is ₦1,000.00 (100000 kobo).'),
    contributionDate: z
      .string()
      .trim()
      .regex(/^\d{4}-\d{2}-\d{2}$/, 'Contribution date must use YYYY-MM-DD format.'),
    transferReference: z.string().trim().min(4, 'Transfer reference must be at least 4 characters.').max(80),
    transferBankName: z.string().trim().min(2, 'Transfer bank name is required.').max(100),
    receiptImage: z.string().trim().min(3, 'Payment receipt proof is required.').max(500),
  })
);

export const verifyPaymentSchema = z
  .object({
    decision: z.enum(['approve', 'reject']),
    rejectionReason: z.string().trim().max(300).optional(),
  })
  .refine(
    (data) =>
      data.decision === 'approve' ||
      (typeof data.rejectionReason === 'string' && data.rejectionReason.trim().length >= 3),
    {
      message: 'A rejection reason (at least 3 characters) is required when rejecting a payment.',
      path: ['rejectionReason'],
    }
  );

export const createWithdrawalSchema = z.preprocess(
  (input) => {
    if (!input || typeof input !== 'object') return input;
    const raw = input as Record<string, unknown>;
    return {
      amountKobo: raw.amountKobo ?? raw.amount_kobo ?? raw.amount,
      destinationBankName: raw.destinationBankName ?? raw.bankName ?? raw.destination_bank_name,
      destinationAccountName: raw.destinationAccountName ?? raw.accountName ?? raw.destination_account_name,
      destinationAccountNumber:
        raw.destinationAccountNumber ?? raw.accountNumber ?? raw.destination_account_number,
    };
  },
  z.object({
    amountKobo: z.coerce
      .number()
      .int()
      .min(10_000, 'Minimum withdrawal amount is ₦100.00 (10000 kobo).'),
    destinationBankName: z.string().trim().min(2, 'Destination bank name is required.').max(100),
    destinationAccountName: z.string().trim().min(2, 'Destination account name is required.').max(120),
    destinationAccountNumber: z
      .string()
      .trim()
      .regex(/^\d{6,12}$/, 'Account number must be 6 to 12 numeric digits.'),
  })
);

export const transactionDecisionSchema = z
  .object({
    decision: z.enum(['approve', 'reject']),
    rejectionReason: z.string().trim().max(300).optional(),
  })
  .refine(
    (data) =>
      data.decision === 'approve' ||
      (typeof data.rejectionReason === 'string' && data.rejectionReason.trim().length >= 3),
    {
      message: 'A rejection reason (at least 3 characters) is required when rejecting a transaction.',
      path: ['rejectionReason'],
    }
  );

export type FirebaseVerifyInput = z.infer<typeof firebaseVerifySchema>;
export type AdminLoginInput = z.infer<typeof adminLoginSchema>;
export type CreateContributionInput = z.infer<typeof createContributionSchema>;
export type VerifyPaymentInput = z.infer<typeof verifyPaymentSchema>;
export type CreateWithdrawalInput = z.infer<typeof createWithdrawalSchema>;
export type TransactionDecisionInput = z.infer<typeof transactionDecisionSchema>;
