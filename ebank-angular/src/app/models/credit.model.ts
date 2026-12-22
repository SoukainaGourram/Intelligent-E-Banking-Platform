export type CreditStatus = 'EN_ATTENTE' | 'ACCEPTEE' | 'REFUSEE';

export interface CreditRequest {
  reference: string;
  clientId: string;
  amount: number;
  durationMonths: number;
  status: CreditStatus;
  channel: 'ANGULAR' | 'TELEGRAM';
  createdAt: string;
  decidedAt: string | null;
  reason: string | null;
}

export interface TelegramLinkCodeResponse {
  code: string;
  expiresAt: string;
}

export interface TelegramLinkStatusResponse {
  linked: boolean;
  telegramChatId: string | null;
  linkedAt: string | null;
}
