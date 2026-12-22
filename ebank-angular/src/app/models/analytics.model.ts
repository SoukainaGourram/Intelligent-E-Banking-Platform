export interface AccountPeriodStats {
  accountId: string;
  windowStart: string;
  windowEnd: string;
  operationCount: number;
  debitCount: number;
  creditCount: number;
  totalDebit: number;
  totalCredit: number;
  netAmount: number;
}

export interface AnalyticsSummaryResponse {
  totalOperations: number;
  totalDebit: number;
  totalCredit: number;
  activeAccounts: number;
  periods: AccountPeriodStats[];
}

export interface BankAccount {
  id: string;
  type: string;
  balance: number;
  customerId: number;
  createdAt: string;
}

export interface BankOperation {
  id: string;
  accountId: string;
  type: 'CREDIT' | 'DEBIT';
  amount: number;
  description: string;
  operationDate: string;
}
