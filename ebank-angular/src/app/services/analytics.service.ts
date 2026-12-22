import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  AnalyticsSummaryResponse,
  BankAccount,
  BankOperation
} from '../models/analytics.model';

@Injectable({ providedIn: 'root' })
export class AnalyticsService {
  private http = inject(HttpClient);
  private gatewayUrl = 'http://localhost:8888';

  getOperationsSummary(): Observable<AnalyticsSummaryResponse> {
    return this.http.get<AnalyticsSummaryResponse>(`${this.gatewayUrl}/analytics/operations/summary`);
  }

  getAccounts(): Observable<BankAccount[]> {
    return this.http.get<BankAccount[]>(`${this.gatewayUrl}/accounts`);
  }

  recordOperation(
    accountId: string,
    type: 'CREDIT' | 'DEBIT',
    amount: number,
    description: string
  ): Observable<BankOperation> {
    return this.http.post<BankOperation>(`${this.gatewayUrl}/accounts/${accountId}/operations`, {
      type,
      amount,
      description
    });
  }
}
