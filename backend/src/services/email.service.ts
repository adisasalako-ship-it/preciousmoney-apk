import nodemailer from 'nodemailer';
import { env } from '../config/env.js';
import { ServiceUnavailableError } from '../utils/errors.js';

export interface SendVerificationCodeParams {
  to: string;
  fullName: string;
  code: string;
}

export interface EmailSender {
  sendVerificationCode(params: SendVerificationCodeParams): Promise<void>;
}

function escapeHtml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

export class NodemailerGmailSender implements EmailSender {
  async sendVerificationCode(params: SendVerificationCodeParams): Promise<void> {
    const smtpUser = (env.SMTP_USER ?? '').trim();
    const smtpPass = (env.SMTP_PASS ?? '').trim();

    if (
      !smtpUser ||
      !smtpPass ||
      smtpUser.includes('your-sender') ||
      smtpPass.includes('your-16-char')
    ) {
      throw new ServiceUnavailableError(
        'EMAIL_DELIVERY_NOT_CONFIGURED',
        'Gmail SMTP delivery is not configured on the server. Set SMTP_USER and SMTP_PASS (Gmail App Password).'
      );
    }

    const transporter = nodemailer.createTransport({
      host: env.SMTP_HOST,
      port: env.SMTP_PORT,
      secure: env.SMTP_SECURE,
      auth: {
        user: smtpUser,
        pass: smtpPass.replace(/\s+/g, ''),
      },
    });

    const safeName = escapeHtml(params.fullName.trim() || 'Member');
    const safeCode = escapeHtml(params.code.trim());
    const fromHeader = (env.SMTP_FROM ?? '').trim() || `PRECIOUSMONEY <${smtpUser}>`;

    await transporter.sendMail({
      from: fromHeader,
      to: params.to.trim(),
      subject: 'Your PRECIOUSMONEY 7-Digit Verification Code',
      text: `Hello ${params.fullName},\n\nYour PRECIOUSMONEY 7-digit verification code is: ${params.code}\n\nThis code expires in 15 minutes.`,
      html: `
        <div style="font-family:Arial,sans-serif;max-width:520px;margin:0 auto;padding:24px;background:#F4F8FF;color:#082654;">
          <div style="background:#0F4C97;padding:20px;border-radius:14px 14px 0 0;text-align:center;">
            <h1 style="color:#FFFFFF;margin:0;letter-spacing:2px;">PRECIOUSMONEY</h1>
            <p style="color:#D6E6FF;margin:6px 0 0;font-size:13px;">Save Daily, Grow Financially.</p>
          </div>
          <div style="background:#FFFFFF;padding:24px;border-radius:0 0 14px 14px;border:1px solid #C8DBFA;">
            <p style="font-size:15px;">Hello <strong>${safeName}</strong>,</p>
            <p style="font-size:14px;color:#3E5A85;">Use the 7-digit verification code below to verify your Gmail address and activate your PRECIOUSMONEY account:</p>
            <div style="margin:22px 0;padding:16px;background:#EEF5FF;border:2px solid #2563EB;border-radius:12px;text-align:center;">
              <span style="font-family:'Courier New',monospace;font-size:30px;font-weight:bold;letter-spacing:6px;color:#0F4C97;">${safeCode}</span>
            </div>
            <p style="font-size:13px;color:#3E5A85;">This code expires in <strong>15 minutes</strong>. Never share this code with anyone.</p>
          </div>
        </div>
      `.trim(),
    });
  }
}
