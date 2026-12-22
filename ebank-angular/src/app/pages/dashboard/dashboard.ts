import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { CreditService } from '../../services/credit.service';
import { AnalyticsService } from '../../services/analytics.service';
import { CreditRequest } from '../../models/credit.model';
import { AnalyticsSummaryResponse, BankAccount } from '../../models/analytics.model';

@Component({
  selector: 'app-dashboard',
  standalone: false,
  templateUrl: './dashboard.html'
})
export class Dashboard implements OnInit, OnDestroy {
  private creditService = inject(CreditService);
  private analyticsService = inject(AnalyticsService);
  private timer?: ReturnType<typeof setInterval>;

  demandes = signal<CreditRequest[]>([]);
  from = signal('');
  to = signal('');

  analytics = signal<AnalyticsSummaryResponse>({
    totalOperations: 0,
    totalDebit: 0,
    totalCredit: 0,
    activeAccounts: 0,
    periods: []
  });
  accounts = signal<BankAccount[]>([]);

  opAccountId = '';
  opType: 'CREDIT' | 'DEBIT' = 'CREDIT';
  opAmount: number | null = null;
  opDescription = '';
  opMessage = signal<string | null>(null);
  opError = signal<string | null>(null);

  filtered = computed(() => {
    const from = this.from() ? new Date(this.from() + 'T00:00:00') : null;
    const to = this.to() ? new Date(this.to() + 'T23:59:59') : null;
    return this.demandes().filter(d => {
      const created = new Date(d.createdAt);
      return (!from || created >= from) && (!to || created <= to);
    });
  });

  enAttente = computed(() => this.filtered().filter(d => d.status === 'EN_ATTENTE').length);
  acceptees = computed(() => this.filtered().filter(d => d.status === 'ACCEPTEE').length);
  refusees = computed(() => this.filtered().filter(d => d.status === 'REFUSEE').length);
  parAngular = computed(() => this.filtered().filter(d => d.channel === 'ANGULAR').length);
  parTelegram = computed(() => this.filtered().filter(d => d.channel === 'TELEGRAM').length);

  delaiMoyen = computed(() => {
    const traitees = this.filtered().filter(d => d.decidedAt);
    if (traitees.length === 0) {
      return '-';
    }
    const totalMs = traitees.reduce(
      (sum, d) => sum + (new Date(d.decidedAt!).getTime() - new Date(d.createdAt).getTime()), 0);
    return this.duree(totalMs / traitees.length);
  });

  ngOnInit() {
    this.load();
    this.loadAccounts();
    this.timer = setInterval(() => this.load(), 3000);
  }

  ngOnDestroy() {
    clearInterval(this.timer);
  }

  load() {
    this.creditService.all().subscribe({
      next: list => this.demandes.set(list),
      error: () => {}
    });
    this.analyticsService.getOperationsSummary().subscribe({
      next: summary => this.analytics.set(summary),
      error: () => {}
    });
  }

  loadAccounts() {
    this.analyticsService.getAccounts().subscribe({
      next: list => {
        this.accounts.set(list);
        if (!this.opAccountId && list.length > 0) {
          this.opAccountId = list[0].id;
        }
      },
      error: () => {}
    });
  }

  submitOperation() {
    this.opMessage.set(null);
    this.opError.set(null);
    if (!this.opAccountId || !this.opAmount || this.opAmount <= 0) {
      this.opError.set('Sélectionnez un compte et saisissez un montant positif.');
      return;
    }
    this.analyticsService
      .recordOperation(this.opAccountId, this.opType, this.opAmount, this.opDescription || this.opType)
      .subscribe({
        next: op => {
          this.opMessage.set(`Opération ${op.id} (${op.type} ${op.amount} DH) publiée sur Kafka.`);
          this.opAmount = null;
          this.opDescription = '';
          this.loadAccounts();
          setTimeout(() => this.load(), 700);
        },
        error: (err: HttpErrorResponse) => {
          this.opError.set(err.error?.message ?? `Erreur ${err.status}`);
        }
      });
  }

  private duree(ms: number): string {
    const minutes = Math.round(ms / 60000);
    if (minutes < 60) {
      return minutes + ' min';
    }
    const heures = Math.floor(minutes / 60);
    if (heures < 24) {
      return heures + ' h ' + (minutes % 60) + ' min';
    }
    return Math.floor(heures / 24) + ' j ' + (heures % 24) + ' h';
  }
}
