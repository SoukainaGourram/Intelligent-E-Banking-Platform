import { Component, OnInit, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { CreditService } from '../../services/credit.service';
import {
  CreditRequest,
  TelegramLinkCodeResponse,
  TelegramLinkStatusResponse
} from '../../models/credit.model';

@Component({
  selector: 'app-mes-demandes',
  standalone: false,
  templateUrl: './mes-demandes.html'
})
export class MesDemandes implements OnInit {
  private creditService = inject(CreditService);

  amount: number | null = null;
  durationMonths: number | null = null;

  step = signal<'form' | 'confirm'>('form');
  sending = signal(false);
  lastReference = signal<string | null>(null);
  error = signal<string | null>(null);
  demandes = signal<CreditRequest[]>([]);

  telegramStatus = signal<TelegramLinkStatusResponse | null>(null);
  telegramCode = signal<TelegramLinkCodeResponse | null>(null);
  telegramBusy = signal(false);

  ngOnInit() {
    this.load();
    this.loadTelegramStatus();
  }

  load() {
    this.creditService.mine().subscribe({
      next: list => this.demandes.set(list),
      error: err => this.error.set(this.message(err))
    });
  }

  loadTelegramStatus() {
    this.creditService.telegramStatus().subscribe({
      next: status => this.telegramStatus.set(status),
      error: () => {}
    });
  }

  generateTelegramCode() {
    this.telegramBusy.set(true);
    this.error.set(null);
    this.creditService.generateTelegramCode().subscribe({
      next: code => {
        this.telegramCode.set(code);
        this.telegramBusy.set(false);
      },
      error: err => {
        this.error.set(this.message(err));
        this.telegramBusy.set(false);
      }
    });
  }

  unlinkTelegram() {
    this.telegramBusy.set(true);
    this.creditService.unlinkTelegram().subscribe({
      next: () => {
        this.telegramCode.set(null);
        this.telegramStatus.set({ linked: false, telegramChatId: null, linkedAt: null });
        this.telegramBusy.set(false);
      },
      error: err => {
        this.error.set(this.message(err));
        this.telegramBusy.set(false);
      }
    });
  }

  review() {
    this.error.set(null);
    this.lastReference.set(null);
    if (!this.amount || !this.durationMonths) {
      this.error.set('Indiquez le montant et la durée.');
      return;
    }
    this.step.set('confirm');
  }

  cancel() {
    this.step.set('form');
  }

  confirm() {
    this.sending.set(true);
    this.creditService.create(this.amount!, this.durationMonths!).subscribe({
      next: demande => {
        this.lastReference.set(demande.reference);
        this.amount = null;
        this.durationMonths = null;
        this.step.set('form');
        this.sending.set(false);
        this.load();
      },
      error: err => {
        this.error.set(this.message(err));
        this.step.set('form');
        this.sending.set(false);
      }
    });
  }

  private message(err: HttpErrorResponse): string {
    return err.error?.message ?? `Erreur ${err.status}`;
  }
}
