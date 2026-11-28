import bcrypt from 'bcrypt';
import { eq } from 'drizzle-orm';
import { env } from '../config/env.js';
import type { DatabaseContext } from './index.js';
import { users, wallets } from './schema.js';

export const DEFAULT_ADMIN_MEMBER_ID = 'RM-ADMIN-0001';
export const DEFAULT_ADMIN_EMAIL = 'abdulwarithsalako@gmail.com';
export const DEFAULT_ADMIN_PASSWORD = process.env.ADMIN_PASSWORD ?? '123456789';

export async function ensureAdminAccount(dbContext: DatabaseContext): Promise<void> {
  const passwordHash = await bcrypt.hash(DEFAULT_ADMIN_PASSWORD, env.BCRYPT_ROUNDS);

  dbContext.sqlite.transaction(() => {
    const existingByMemberId = dbContext.db
      .select()
      .from(users)
      .where(eq(users.memberId, DEFAULT_ADMIN_MEMBER_ID))
      .get();

    if (existingByMemberId) {
      dbContext.db
        .update(users)
        .set({
          email: DEFAULT_ADMIN_EMAIL,
          passwordHash,
          role: 'admin',
          status: 'active',
          emailVerified: true,
        })
        .where(eq(users.id, existingByMemberId.id))
        .run();
      return;
    }

    const existingByEmail = dbContext.db
      .select()
      .from(users)
      .where(eq(users.email, DEFAULT_ADMIN_EMAIL))
      .get();

    if (existingByEmail) {
      dbContext.db
        .update(users)
        .set({
          passwordHash,
          role: 'admin',
          status: 'active',
          emailVerified: true,
        })
        .where(eq(users.id, existingByEmail.id))
        .run();
      return;
    }

    const insertedAdmin = dbContext.db
      .insert(users)
      .values({
        memberId: DEFAULT_ADMIN_MEMBER_ID,
        fullName: 'ROYALMONEY Administrator',
        email: DEFAULT_ADMIN_EMAIL,
        phone: '+2348000000001',
        passwordHash,
        role: 'admin',
        status: 'active',
        emailVerified: true,
      })
      .returning()
      .get();

    dbContext.db
      .insert(wallets)
      .values({
        userId: insertedAdmin.id,
        balance: 0,
      })
      .run();
  })();
}
