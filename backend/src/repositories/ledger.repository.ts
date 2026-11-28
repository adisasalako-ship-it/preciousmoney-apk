import type Database from 'better-sqlite3';
import {
  BadRequestError,
  ConflictError,
  ForbiddenError,
  NotFoundError,
} from '../utils/errors.js';

export interface ContributionProgrammeDto {
  id: number;
  programmeName: string;
  dailyAmountKobo: number;
  startDate: string;
  closingDate: string;
  status: 'pending' | 'active' | 'closed';
}

export interface BankAccountDto {
  id: number;
  bankName: string;
  accountName: string;
  accountNumber: string;
  status: 'active' | 'inactive';
}

export interface ContributionRecordDto {
  id: number;
  userId: number;
  memberId?: string;
  memberName?: string;
  programmeId: number;
  programmeName: string;
  amountKobo: number;
  contributionDate: string;
  status: 'pending' | 'approved' | 'rejected';
  transferReference: string | null;
  transferBankName: string | null;
  verificationStatus: 'pending' | 'approved' | 'rejected' | null;
  rejectionReason: string | null;
  createdAt: string;
}

export interface StreakSummaryDto {
  currentStreak: number;
  longestStreak: number;
  maxCycleDays: number;
  approvedDaysCount: number;
  totalApprovedKobo: number;
  totalPendingKobo: number;
}

export interface PaymentReceiptDto {
  receiptId: number;
  transactionId: number;
  contributionId: number | null;
  userId: number;
  memberId: string;
  memberName: string;
  transferReference: string;
  amountKobo: number;
  transferBankName: string | null;
  receiptImage: string;
  verificationStatus: 'pending' | 'approved' | 'rejected';
  rejectionReason: string | null;
  verifiedBy: number | null;
  verifiedAt: string | null;
  submittedAt: string | null;
}

export interface TransactionRecordDto {
  id: number;
  userId: number;
  memberId?: string;
  memberName?: string;
  transactionReference: string;
  amountKobo: number;
  transactionType: string;
  status: 'pending' | 'approved' | 'rejected';
  programmeId: number | null;
  description: string | null;
  createdAt: string;
}

export interface TransactionSummaryDto {
  walletBalanceKobo: number;
  approvedContributionsKobo: number;
  pendingContributionsKobo: number;
  approvedWithdrawalsKobo: number;
  pendingWithdrawalsKobo: number;
  totalTransactionsCount: number;
}

export class BetterSqliteLedgerRepository {
  constructor(private readonly sqlite: Database.Database) {
    this.sqlite.pragma('foreign_keys = ON');
  }

  listProgrammes(activeOnly = false): ContributionProgrammeDto[] {
    const sql = activeOnly
      ? `SELECT id, programme_name, daily_amount, start_date, closing_date, status
         FROM contribution_programmes WHERE status = 'active' ORDER BY id ASC`
      : `SELECT id, programme_name, daily_amount, start_date, closing_date, status
         FROM contribution_programmes ORDER BY id ASC`;

    return this.sqlite
      .prepare<
        [],
        {
          id: number;
          programme_name: string;
          daily_amount: number;
          start_date: string;
          closing_date: string;
          status: 'pending' | 'active' | 'closed';
        }
      >(sql)
      .all()
      .map((r) => ({
        id: r.id,
        programmeName: r.programme_name,
        dailyAmountKobo: r.daily_amount,
        startDate: r.start_date,
        closingDate: r.closing_date,
        status: r.status,
      }));
  }

  listBankAccounts(activeOnly = true): BankAccountDto[] {
    const sql = activeOnly
      ? `SELECT id, bank_name, account_name, account_number, status
         FROM bank_accounts WHERE status = 'active' ORDER BY id ASC`
      : `SELECT id, bank_name, account_name, account_number, status
         FROM bank_accounts ORDER BY id ASC`;

    return this.sqlite
      .prepare<
        [],
        {
          id: number;
          bank_name: string;
          account_name: string;
          account_number: string;
          status: 'active' | 'inactive';
        }
      >(sql)
      .all()
      .map((r) => ({
        id: r.id,
        bankName: r.bank_name,
        accountName: r.account_name,
        accountNumber: r.account_number,
        status: r.status,
      }));
  }

  listContributions(params: {
    userId?: number;
    status?: 'pending' | 'approved' | 'rejected';
    limit?: number;
  }): ContributionRecordDto[] {
    const conditions: string[] = [];
    const bindings: Array<string | number> = [];
    if (params.userId !== undefined) {
      conditions.push('c.user_id = ?');
      bindings.push(params.userId);
    }
    if (params.status) {
      conditions.push('c.status = ?');
      bindings.push(params.status);
    }
    const whereClause = conditions.length > 0 ? `WHERE ${conditions.join(' AND ')}` : '';
    const limit = Math.max(1, Math.min(params.limit ?? 100, 500));
    bindings.push(limit);

    return this.sqlite
      .prepare<
        Array<string | number>,
        {
          id: number;
          user_id: number;
          member_id: string;
          full_name: string;
          programme_id: number;
          programme_name: string;
          amount: number;
          contribution_date: string;
          status: 'pending' | 'approved' | 'rejected';
          transaction_reference: string | null;
          transfer_bank_name: string | null;
          verification_status: 'pending' | 'approved' | 'rejected' | null;
          rejection_reason: string | null;
          created_at: string;
        }
      >(
        `SELECT c.id, c.user_id, u.member_id, u.full_name, c.programme_id, cp.programme_name,
                c.amount, c.contribution_date, c.status,
                t.transaction_reference, pr.transfer_bank_name, pr.verification_status,
                pr.rejection_reason, c.created_at
         FROM contributions c
         INNER JOIN users u ON u.id = c.user_id
         INNER JOIN contribution_programmes cp ON cp.id = c.programme_id
         LEFT JOIN payment_receipts pr ON pr.contribution_id = c.id
         LEFT JOIN transactions t ON t.id = pr.transaction_id
         ${whereClause}
         ORDER BY c.id DESC
         LIMIT ?`
      )
      .all(...bindings)
      .map((r) => ({
        id: r.id,
        userId: r.user_id,
        memberId: r.member_id,
        memberName: r.full_name,
        programmeId: r.programme_id,
        programmeName: r.programme_name,
        amountKobo: r.amount,
        contributionDate: r.contribution_date,
        status: r.status,
        transferReference: r.transaction_reference,
        transferBankName: r.transfer_bank_name,
        verificationStatus: r.verification_status,
        rejectionReason: r.rejection_reason,
        createdAt: r.created_at,
      }));
  }

  getMemberStreakSummary(userId: number): StreakSummaryDto {
    const rows = this.sqlite
      .prepare<
        [number],
        { contribution_date: string; amount: number; status: 'pending' | 'approved' | 'rejected' }
      >(
        `SELECT contribution_date, amount, status
         FROM contributions
         WHERE user_id = ?`
      )
      .all(userId);

    const approvedDates = Array.from(
      new Set(rows.filter((r) => r.status === 'approved').map((r) => r.contribution_date))
    ).sort();

    let longest = 0;
    let run = 0;
    let prevDayEpoch: number | null = null;
    for (const iso of approvedDates) {
      const epochDay = Math.floor(Date.parse(`${iso}T00:00:00Z`) / 86_400_000);
      if (Number.isNaN(epochDay)) continue;
      if (prevDayEpoch !== null && epochDay === prevDayEpoch + 1) {
        run += 1;
      } else {
        run = 1;
      }
      if (run > longest) longest = run;
      prevDayEpoch = epochDay;
    }

    const totalApprovedKobo = rows
      .filter((r) => r.status === 'approved')
      .reduce((acc, r) => acc + r.amount, 0);
    const totalPendingKobo = rows
      .filter((r) => r.status === 'pending')
      .reduce((acc, r) => acc + r.amount, 0);

    return {
      currentStreak: Math.min(31, run),
      longestStreak: Math.min(31, longest),
      maxCycleDays: 31,
      approvedDaysCount: approvedDates.length,
      totalApprovedKobo,
      totalPendingKobo,
    };
  }

  createContributionWithPayment(params: {
    userId: number;
    programmeId: number;
    amountKobo: number;
    contributionDate: string;
    transferReference: string;
    transferBankName: string;
    receiptImage: string;
  }): {
    contribution: ContributionRecordDto;
    transaction: TransactionRecordDto;
    paymentReceipt: PaymentReceiptDto;
  } {
    const cleanRef = params.transferReference.trim().toUpperCase();
    const tx = this.sqlite.transaction(() => {
      const user = this.sqlite
        .prepare<[number], { id: number; member_id: string; full_name: string; status: string }>(
          `SELECT id, member_id, full_name, status FROM users WHERE id = ?`
        )
        .get(params.userId);
      if (!user) throw new NotFoundError('User account not found.');
      if (user.status !== 'active') {
        throw new ForbiddenError(`Account is ${user.status}. Cannot submit contributions.`);
      }

      const prog = this.sqlite
        .prepare<[number], { id: number; programme_name: string; status: string }>(
          `SELECT id, programme_name, status FROM contribution_programmes WHERE id = ?`
        )
        .get(params.programmeId);
      if (!prog) throw new NotFoundError('Contribution programme not found.');
      if (prog.status !== 'active') {
        throw new BadRequestError('Selected contribution programme is not active.');
      }

      const duplicateDaily = this.sqlite
        .prepare<[number, number, string], { id: number }>(
          `SELECT id FROM contributions
           WHERE user_id = ? AND programme_id = ? AND contribution_date = ?
             AND status IN ('pending', 'approved')
           LIMIT 1`
        )
        .get(params.userId, params.programmeId, params.contributionDate);
      if (duplicateDaily) {
        throw new ConflictError(
          `An active contribution already exists for ${params.contributionDate}.`
        );
      }

      const duplicateRef = this.sqlite
        .prepare<[string], { id: number }>(
          `SELECT id FROM transactions WHERE transaction_reference = ? LIMIT 1`
        )
        .get(cleanRef);
      if (duplicateRef) {
        throw new ConflictError('Transfer reference has already been submitted.');
      }

      const insertedContrib = this.sqlite
        .prepare<
          [number, number, number, string],
          { id: number; created_at: string }
        >(
          `INSERT INTO contributions (user_id, programme_id, amount, contribution_date, status)
           VALUES (?, ?, ?, ?, 'pending')
           RETURNING id, created_at`
        )
        .get(params.userId, params.programmeId, params.amountKobo, params.contributionDate);
      if (!insertedContrib) throw new Error('Failed to create contribution record.');

      const insertedTx = this.sqlite
        .prepare<
          [number, string, number, number, string],
          { id: number; created_at: string }
        >(
          `INSERT INTO transactions (user_id, transaction_reference, amount, transaction_type, status, programme_id, description)
           VALUES (?, ?, ?, 'CONTRIBUTION', 'pending', ?, ?)
           RETURNING id, created_at`
        )
        .get(
          params.userId,
          cleanRef,
          params.amountKobo,
          params.programmeId,
          `Daily contribution for ${params.contributionDate} via ${params.transferBankName}`
        );
      if (!insertedTx) throw new Error('Failed to create transaction record.');

      const insertedReceipt = this.sqlite
        .prepare<
          [number, number, number, string, string],
          { id: number; submitted_at: string }
        >(
          `INSERT INTO payment_receipts (user_id, transaction_id, contribution_id, receipt_image, verification_status, transfer_bank_name, submitted_at)
           VALUES (?, ?, ?, ?, 'pending', ?, CURRENT_TIMESTAMP)
           RETURNING id, submitted_at`
        )
        .get(
          params.userId,
          insertedTx.id,
          insertedContrib.id,
          params.receiptImage,
          params.transferBankName
        );
      if (!insertedReceipt) throw new Error('Failed to create payment receipt record.');

      return {
        contribution: {
          id: insertedContrib.id,
          userId: params.userId,
          memberId: user.member_id,
          memberName: user.full_name,
          programmeId: params.programmeId,
          programmeName: prog.programme_name,
          amountKobo: params.amountKobo,
          contributionDate: params.contributionDate,
          status: 'pending' as const,
          transferReference: cleanRef,
          transferBankName: params.transferBankName,
          verificationStatus: 'pending' as const,
          rejectionReason: null,
          createdAt: insertedContrib.created_at,
        },
        transaction: {
          id: insertedTx.id,
          userId: params.userId,
          memberId: user.member_id,
          memberName: user.full_name,
          transactionReference: cleanRef,
          amountKobo: params.amountKobo,
          transactionType: 'CONTRIBUTION',
          status: 'pending' as const,
          programmeId: params.programmeId,
          description: `Daily contribution for ${params.contributionDate} via ${params.transferBankName}`,
          createdAt: insertedTx.created_at,
        },
        paymentReceipt: {
          receiptId: insertedReceipt.id,
          transactionId: insertedTx.id,
          contributionId: insertedContrib.id,
          userId: params.userId,
          memberId: user.member_id,
          memberName: user.full_name,
          transferReference: cleanRef,
          amountKobo: params.amountKobo,
          transferBankName: params.transferBankName,
          receiptImage: params.receiptImage,
          verificationStatus: 'pending' as const,
          rejectionReason: null,
          verifiedBy: null,
          verifiedAt: null,
          submittedAt: insertedReceipt.submitted_at,
        },
      };
    });

    return tx();
  }

  listPayments(params: {
    userId?: number;
    status?: 'pending' | 'approved' | 'rejected';
    limit?: number;
  }): PaymentReceiptDto[] {
    const conditions: string[] = [];
    const bindings: Array<string | number> = [];
    if (params.userId !== undefined) {
      conditions.push('pr.user_id = ?');
      bindings.push(params.userId);
    }
    if (params.status) {
      conditions.push('pr.verification_status = ?');
      bindings.push(params.status);
    }
    const whereClause = conditions.length > 0 ? `WHERE ${conditions.join(' AND ')}` : '';
    const limit = Math.max(1, Math.min(params.limit ?? 100, 500));
    bindings.push(limit);

    return this.sqlite
      .prepare<
        Array<string | number>,
        {
          id: number;
          transaction_id: number;
          contribution_id: number | null;
          user_id: number;
          member_id: string;
          full_name: string;
          transaction_reference: string;
          amount: number;
          transfer_bank_name: string | null;
          receipt_image: string;
          verification_status: 'pending' | 'approved' | 'rejected';
          rejection_reason: string | null;
          verified_by: number | null;
          verified_at: string | null;
          submitted_at: string | null;
        }
      >(
        `SELECT pr.id, pr.transaction_id, pr.contribution_id, pr.user_id,
                u.member_id, u.full_name, t.transaction_reference, t.amount,
                pr.transfer_bank_name, pr.receipt_image, pr.verification_status,
                pr.rejection_reason, pr.verified_by, pr.verified_at, pr.submitted_at
         FROM payment_receipts pr
         INNER JOIN users u ON u.id = pr.user_id
         INNER JOIN transactions t ON t.id = pr.transaction_id
         ${whereClause}
         ORDER BY pr.id DESC
         LIMIT ?`
      )
      .all(...bindings)
      .map((r) => ({
        receiptId: r.id,
        transactionId: r.transaction_id,
        contributionId: r.contribution_id,
        userId: r.user_id,
        memberId: r.member_id,
        memberName: r.full_name,
        transferReference: r.transaction_reference,
        amountKobo: r.amount,
        transferBankName: r.transfer_bank_name,
        receiptImage: r.receipt_image,
        verificationStatus: r.verification_status,
        rejectionReason: r.rejection_reason,
        verifiedBy: r.verified_by,
        verifiedAt: r.verified_at,
        submittedAt: r.submitted_at,
      }));
  }

  verifyPaymentAtomically(params: {
    receiptId: number;
    adminUserId: number;
    decision: 'approve' | 'reject';
    rejectionReason?: string;
  }): {
    receiptId: number;
    transactionId: number;
    contributionId: number | null;
    userId: number;
    amountKobo: number;
    status: 'approved' | 'rejected';
    newWalletBalanceKobo: number;
  } {
    const nextStatus = params.decision === 'approve' ? 'approved' : 'rejected';
    const cleanReason =
      params.decision === 'reject' ? (params.rejectionReason?.trim() || 'Receipt rejected.') : null;

    const tx = this.sqlite.transaction(() => {
      const receipt = this.sqlite
        .prepare<
          [number],
          {
            id: number;
            user_id: number;
            transaction_id: number;
            contribution_id: number | null;
            verification_status: string;
            amount: number;
            transaction_reference: string;
          }
        >(
          `SELECT pr.id, pr.user_id, pr.transaction_id, pr.contribution_id,
                  pr.verification_status, t.amount, t.transaction_reference
           FROM payment_receipts pr
           INNER JOIN transactions t ON t.id = pr.transaction_id
           WHERE pr.id = ? LIMIT 1`
        )
        .get(params.receiptId);

      if (!receipt) {
        throw new NotFoundError('Payment receipt submission not found.');
      }
      if (receipt.verification_status !== 'pending') {
        throw new ConflictError(
          `Payment receipt has already been ${receipt.verification_status}. Duplicate verification blocked.`
        );
      }

      this.sqlite
        .prepare(
          `UPDATE payment_receipts
           SET verification_status = ?,
               rejection_reason = ?,
               verified_by = ?,
               verified_at = CURRENT_TIMESTAMP
           WHERE id = ? AND verification_status = 'pending'`
        )
        .run(nextStatus, cleanReason, params.adminUserId, receipt.id);

      this.sqlite
        .prepare(`UPDATE transactions SET status = ? WHERE id = ?`)
        .run(nextStatus, receipt.transaction_id);

      if (receipt.contribution_id !== null) {
        this.sqlite
          .prepare(`UPDATE contributions SET status = ? WHERE id = ?`)
          .run(nextStatus, receipt.contribution_id);
      }

      if (params.decision === 'approve') {
        this.sqlite
          .prepare(
            `INSERT INTO wallets (user_id, balance) VALUES (?, ?)
             ON CONFLICT(user_id) DO UPDATE SET
               balance = balance + excluded.balance,
               updated_at = CURRENT_TIMESTAMP`
          )
          .run(receipt.user_id, receipt.amount);
      }

      const walletRow = this.sqlite
        .prepare<[number], { balance: number }>(`SELECT balance FROM wallets WHERE user_id = ?`)
        .get(receipt.user_id);

      this.sqlite
        .prepare(`INSERT INTO notifications (user_id, title, message, read_status) VALUES (?, ?, ?, 0)`)
        .run(
          receipt.user_id,
          params.decision === 'approve' ? 'Payment Verified' : 'Payment Rejected',
          params.decision === 'approve'
            ? `Transfer ${receipt.transaction_reference} (${receipt.amount} kobo) was verified and credited to your wallet.`
            : `Transfer ${receipt.transaction_reference} was rejected: ${cleanReason}`
        );

      this.sqlite
        .prepare(`INSERT INTO audit_logs (administrator_id, action, description) VALUES (?, ?, ?)`)
        .run(
          params.adminUserId,
          params.decision === 'approve' ? 'APPROVE_PAYMENT' : 'REJECT_PAYMENT',
          `${params.decision === 'approve' ? 'Approved' : 'Rejected'} receipt #${receipt.id} (${receipt.transaction_reference}, ${receipt.amount} kobo).`
        );

      return {
        receiptId: receipt.id,
        transactionId: receipt.transaction_id,
        contributionId: receipt.contribution_id,
        userId: receipt.user_id,
        amountKobo: receipt.amount,
        status: nextStatus as 'approved' | 'rejected',
        newWalletBalanceKobo: Number(walletRow?.balance ?? 0),
      };
    });

    return tx();
  }

  listTransactions(params: {
    userId?: number;
    type?: string;
    status?: 'pending' | 'approved' | 'rejected';
    limit?: number;
  }): TransactionRecordDto[] {
    const conditions: string[] = [];
    const bindings: Array<string | number> = [];
    if (params.userId !== undefined) {
      conditions.push('t.user_id = ?');
      bindings.push(params.userId);
    }
    if (params.type) {
      conditions.push('UPPER(t.transaction_type) = UPPER(?)');
      bindings.push(params.type.trim());
    }
    if (params.status) {
      conditions.push('t.status = ?');
      bindings.push(params.status);
    }
    const whereClause = conditions.length > 0 ? `WHERE ${conditions.join(' AND ')}` : '';
    const limit = Math.max(1, Math.min(params.limit ?? 100, 500));
    bindings.push(limit);

    return this.sqlite
      .prepare<
        Array<string | number>,
        {
          id: number;
          user_id: number;
          member_id: string;
          full_name: string;
          transaction_reference: string;
          amount: number;
          transaction_type: string;
          status: 'pending' | 'approved' | 'rejected';
          programme_id: number | null;
          description: string | null;
          created_at: string;
        }
      >(
        `SELECT t.id, t.user_id, u.member_id, u.full_name, t.transaction_reference,
                t.amount, t.transaction_type, t.status, t.programme_id, t.description, t.created_at
         FROM transactions t
         INNER JOIN users u ON u.id = t.user_id
         ${whereClause}
         ORDER BY t.id DESC
         LIMIT ?`
      )
      .all(...bindings)
      .map((r) => ({
        id: r.id,
        userId: r.user_id,
        memberId: r.member_id,
        memberName: r.full_name,
        transactionReference: r.transaction_reference,
        amountKobo: r.amount,
        transactionType: r.transaction_type,
        status: r.status,
        programmeId: r.programme_id,
        description: r.description,
        createdAt: r.created_at,
      }));
  }

  findTransactionById(transactionId: number): TransactionRecordDto | null {
    const r = this.sqlite
      .prepare<
        [number],
        {
          id: number;
          user_id: number;
          member_id: string;
          full_name: string;
          transaction_reference: string;
          amount: number;
          transaction_type: string;
          status: 'pending' | 'approved' | 'rejected';
          programme_id: number | null;
          description: string | null;
          created_at: string;
        }
      >(
        `SELECT t.id, t.user_id, u.member_id, u.full_name, t.transaction_reference,
                t.amount, t.transaction_type, t.status, t.programme_id, t.description, t.created_at
         FROM transactions t
         INNER JOIN users u ON u.id = t.user_id
         WHERE t.id = ? LIMIT 1`
      )
      .get(transactionId);

    if (!r) return null;
    return {
      id: r.id,
      userId: r.user_id,
      memberId: r.member_id,
      memberName: r.full_name,
      transactionReference: r.transaction_reference,
      amountKobo: r.amount,
      transactionType: r.transaction_type,
      status: r.status,
      programmeId: r.programme_id,
      description: r.description,
      createdAt: r.created_at,
    };
  }

  getTransactionSummary(userId?: number): TransactionSummaryDto {
    const txSql =
      userId !== undefined
        ? `SELECT transaction_type, status, SUM(amount) AS total, COUNT(*) AS cnt
           FROM transactions WHERE user_id = ? GROUP BY transaction_type, status`
        : `SELECT transaction_type, status, SUM(amount) AS total, COUNT(*) AS cnt
           FROM transactions GROUP BY transaction_type, status`;

    const grouped = (
      userId !== undefined
        ? this.sqlite
            .prepare<[number], { transaction_type: string; status: string; total: number; cnt: number }>(txSql)
            .all(userId)
        : this.sqlite
            .prepare<[], { transaction_type: string; status: string; total: number; cnt: number }>(txSql)
            .all()
    );

    const walletRow =
      userId !== undefined
        ? this.sqlite
            .prepare<[number], { bal: number }>(`SELECT COALESCE(balance, 0) AS bal FROM wallets WHERE user_id = ?`)
            .get(userId)
        : this.sqlite
            .prepare<[], { bal: number }>(`SELECT COALESCE(SUM(balance), 0) AS bal FROM wallets`)
            .get();

    const sumMatching = (type: string, status: string) =>
      grouped
        .filter((g) => g.transaction_type.toUpperCase() === type && g.status === status)
        .reduce((acc, g) => acc + Number(g.total ?? 0), 0);

    return {
      walletBalanceKobo: Number(walletRow?.bal ?? 0),
      approvedContributionsKobo: sumMatching('CONTRIBUTION', 'approved'),
      pendingContributionsKobo: sumMatching('CONTRIBUTION', 'pending'),
      approvedWithdrawalsKobo: sumMatching('WITHDRAWAL', 'approved'),
      pendingWithdrawalsKobo: sumMatching('WITHDRAWAL', 'pending'),
      totalTransactionsCount: grouped.reduce((acc, g) => acc + Number(g.cnt ?? 0), 0),
    };
  }

  createWithdrawalAtomically(params: {
    userId: number;
    amountKobo: number;
    payoutReference: string;
    bankName: string;
    accountName: string;
    accountNumber: string;
  }): TransactionRecordDto {
    const tx = this.sqlite.transaction(() => {
      const wallet = this.sqlite
        .prepare<[number], { balance: number }>(`SELECT balance FROM wallets WHERE user_id = ?`)
        .get(params.userId);
      const balance = Number(wallet?.balance ?? 0);

      const pendingRow = this.sqlite
        .prepare<[number], { pending: number }>(
          `SELECT COALESCE(SUM(amount), 0) AS pending
           FROM transactions
           WHERE user_id = ? AND UPPER(transaction_type) = 'WITHDRAWAL' AND status = 'pending'`
        )
        .get(params.userId);
      const available = balance - Number(pendingRow?.pending ?? 0);
      if (available < params.amountKobo) {
        throw new BadRequestError(
          `Insufficient available balance (${available} kobo available).`
        );
      }

      const desc = `Withdrawal to ${params.bankName} (${params.accountNumber} - ${params.accountName})`;
      const inserted = this.sqlite
        .prepare<
          [number, string, number, string],
          { id: number; created_at: string }
        >(
          `INSERT INTO transactions (user_id, transaction_reference, amount, transaction_type, status, description)
           VALUES (?, ?, ?, 'WITHDRAWAL', 'pending', ?)
           RETURNING id, created_at`
        )
        .get(params.userId, params.payoutReference, params.amountKobo, desc);
      if (!inserted) throw new Error('Failed to create withdrawal transaction.');

      return {
        id: inserted.id,
        userId: params.userId,
        transactionReference: params.payoutReference,
        amountKobo: params.amountKobo,
        transactionType: 'WITHDRAWAL',
        status: 'pending' as const,
        programmeId: null,
        description: desc,
        createdAt: inserted.created_at,
      };
    });

    return tx();
  }

  decideTransactionAtomically(params: {
    transactionId: number;
    adminUserId: number;
    decision: 'approve' | 'reject';
    rejectionReason?: string;
  }): {
    transaction: TransactionRecordDto;
    newWalletBalanceKobo: number;
  } {
    const nextStatus = params.decision === 'approve' ? 'approved' : 'rejected';
    const tx = this.sqlite.transaction(() => {
      const existing = this.findTransactionById(params.transactionId);
      if (!existing) throw new NotFoundError('Transaction not found.');
      if (existing.status !== 'pending') {
        throw new ConflictError(`Transaction is already ${existing.status}.`);
      }

      if (existing.transactionType.toUpperCase() === 'WITHDRAWAL' && params.decision === 'approve') {
        const wallet = this.sqlite
          .prepare<[number], { balance: number }>(`SELECT balance FROM wallets WHERE user_id = ?`)
          .get(existing.userId);
        const bal = Number(wallet?.balance ?? 0);
        if (bal < existing.amountKobo) {
          throw new BadRequestError('Member wallet balance is insufficient to approve withdrawal.');
        }
        this.sqlite
          .prepare(`UPDATE wallets SET balance = balance - ?, updated_at = CURRENT_TIMESTAMP WHERE user_id = ?`)
          .run(existing.amountKobo, existing.userId);
      } else if (
        existing.transactionType.toUpperCase() === 'CONTRIBUTION' &&
        params.decision === 'approve'
      ) {
        const linkedReceipt = this.sqlite
          .prepare<[number], { id: number }>(`SELECT id FROM payment_receipts WHERE transaction_id = ? LIMIT 1`)
          .get(existing.id);
        if (linkedReceipt) {
          throw new ConflictError(
            'Use /api/payments/:receiptId/verify to verify contribution payment receipts.'
          );
        }
        this.sqlite
          .prepare(`UPDATE wallets SET balance = balance + ?, updated_at = CURRENT_TIMESTAMP WHERE user_id = ?`)
          .run(existing.amountKobo, existing.userId);
      }

      this.sqlite
        .prepare(`UPDATE transactions SET status = ? WHERE id = ? AND status = 'pending'`)
        .run(nextStatus, existing.id);

      const walletAfter = this.sqlite
        .prepare<[number], { balance: number }>(`SELECT balance FROM wallets WHERE user_id = ?`)
        .get(existing.userId);

      this.sqlite
        .prepare(`INSERT INTO notifications (user_id, title, message, read_status) VALUES (?, ?, ?, 0)`)
        .run(
          existing.userId,
          params.decision === 'approve' ? 'Transaction Approved' : 'Transaction Rejected',
          params.decision === 'approve'
            ? `Transaction ${existing.transactionReference} (${existing.amountKobo} kobo) was approved.`
            : `Transaction ${existing.transactionReference} was rejected: ${params.rejectionReason ?? 'Rejected by admin.'}`
        );

      this.sqlite
        .prepare(`INSERT INTO audit_logs (administrator_id, action, description) VALUES (?, ?, ?)`)
        .run(
          params.adminUserId,
          `${nextStatus.toUpperCase()}_TRANSACTION`,
          `${params.decision === 'approve' ? 'Approved' : 'Rejected'} ${existing.transactionType} #${existing.id} (${existing.transactionReference}).`
        );

      return {
        transaction: { ...existing, status: nextStatus as 'approved' | 'rejected' },
        newWalletBalanceKobo: Number(walletAfter?.balance ?? 0),
      };
    });

    return tx();
  }
}
