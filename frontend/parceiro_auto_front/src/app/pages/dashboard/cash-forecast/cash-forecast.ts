import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { forkJoin } from 'rxjs';
import { CashForecastService } from './cash-forecast.service';
import { AccountForecast, ForecastMovement, GeneratedTransaction } from './cash-forecast.model';
import { chartGeometry } from './chart';

const FREQUENCY_LABEL: Record<GeneratedTransaction['frequency'], string> = {
  DAILY: 'diária',
  WEEKLY: 'semanal',
  MONTHLY: 'mensal',
  YEARLY: 'anual',
};

// Card do painel: saldo previsto em 90 dias e lancamentos criados pela recorrencia.
@Component({
  selector: 'app-cash-forecast',
  templateUrl: './cash-forecast.html',
  styleUrl: './cash-forecast.scss',
})
export class CashForecast {
  private service = inject(CashForecastService);

  companyId = input.required<number>();
  /** Muda quando o painel lanca algo: recalcula. */
  refresh = input(0);

  readonly width = 400;
  readonly height = 120;

  accounts = signal<AccountForecast[]>([]);
  generated = signal<GeneratedTransaction[]>([]);
  selectedId = signal<number | null>(null);
  loading = signal(false);
  error = signal<string | null>(null);

  selected = computed(() => {
    const list = this.accounts();
    return list.find(account => account.bankAccountId === this.selectedId()) ?? list.at(0) ?? null;
  });

  chart = computed(() => {
    const account = this.selected();
    return account ? chartGeometry(account.days, account.firstNegativeDate, this.width, this.height) : null;
  });

  /** Saldo no primeiro dia negativo. */
  negativeBalance = computed(() => {
    const account = this.selected();
    return account?.days.find(day => day.date === account.firstNegativeDate)?.balance ?? 0;
  });

  /** Saidas que caem ate o primeiro dia negativo: o que puxa o saldo para baixo. */
  causes = computed<ForecastMovement[]>(() => {
    const account = this.selected();
    if (!account?.firstNegativeDate) return [];
    const limit = account.firstNegativeDate;
    return account.movements
      .filter(movement => movement.type === 'SAIDA' && movement.date <= limit)
      .sort((a, b) => b.value - a.value)
      .slice(0, 2);
  });

  constructor() {
    effect(onCleanup => {
      const companyId = this.companyId();
      this.refresh();
      untracked(() => {
        this.loading.set(true);
        this.error.set(null);
        const subscription = forkJoin({
          accounts: this.service.forecast(companyId),
          generated: this.service.generated(companyId),
        }).subscribe({
          next: ({ accounts, generated }) => {
            this.accounts.set(accounts);
            this.generated.set(generated);
            this.selectedId.set((accounts.find(account => account.defaultAccount) ?? accounts[0])?.bankAccountId ?? null);
            this.loading.set(false);
          },
          error: () => {
            this.loading.set(false);
            this.error.set('Não foi possível calcular a previsão de saldo.');
          },
        });
        onCleanup(() => subscription.unsubscribe());
      });
    });
  }

  selectAccount(value: string): void {
    this.selectedId.set(Number(value));
  }

  frequencyLabel(item: GeneratedTransaction): string {
    return FREQUENCY_LABEL[item.frequency];
  }

  formatCurrency(value: number): string {
    return value.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
  }

  date(iso: string): string {
    const [, month, day] = iso.split('-');
    return `${day}/${month}`;
  }
}
