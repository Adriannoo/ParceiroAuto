import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { forkJoin } from 'rxjs';
import { OwnerToolsService } from '../../owner-tools/owner-tools.service';
import { FreeBalance as FreeBalanceData, SpendAnswer, TaxMode, TaxSetting } from '../../owner-tools/owner-tools.model';
import { brl, dayMonth, monthName, todayIso } from '../../../shared/format';

// Card do painel: saldo livre (o que sobra depois do imposto guardado) e o "posso gastar?".
@Component({
  selector: 'app-free-balance',
  templateUrl: './free-balance.html',
  styleUrl: './free-balance.scss',
})
export class FreeBalance {
  private service = inject(OwnerToolsService);

  companyId = input.required<number>();
  /** Muda quando o painel lanca algo: recalcula. */
  refresh = input(0);

  summary = signal<FreeBalanceData | null>(null);
  setting = signal<TaxSetting | null>(null);
  loading = signal(false);
  error = signal<string | null>(null);

  editing = signal(false);
  mode = signal<TaxMode>('PERCENTUAL');
  amount = signal('');
  dueDay = signal('20');

  spendValue = signal('');
  spendDate = signal(todayIso());
  answer = signal<SpendAnswer | null>(null);
  asking = signal(false);

  readonly brl = brl;
  readonly dayMonth = dayMonth;
  readonly monthName = monthName;

  /** Parte do saldo que ja e do imposto, para a barra (0 a 100). */
  reservedPercent = computed(() => {
    const data = this.summary();
    if (!data || data.bankBalance <= 0) return 0;
    return Math.min(100, Math.round((data.taxReserved / data.bankBalance) * 100));
  });

  /** DAS cujo mes ja comecou e que tem valor: e o que esta guardado hoje. */
  reservedDues = computed(() => {
    const month = todayIso().slice(0, 7);
    return (this.summary()?.dues ?? []).filter(due => due.competence <= month && due.amount > 0);
  });

  answerText = computed(() => {
    const answer = this.answer();
    if (!answer) return '';
    if (answer.fits) {
      return `Pode. Com ${brl(answer.value)} em ${dayMonth(answer.date)}, o pior dia vira `
        + `${dayMonth(answer.lowestDate)} com ${brl(answer.lowestBalance)}.`;
    }
    const red = `Agora não: o saldo livre fica negativo em ${dayMonth(answer.firstNegativeDate ?? answer.lowestDate)} `
      + `e chega a ${brl(answer.lowestBalance)} em ${dayMonth(answer.lowestDate)}.`;
    return answer.earliestFitDate
      ? `${red} Cabe a partir de ${dayMonth(answer.earliestFitDate)}.`
      : `${red} Não cabe nos próximos 90 dias sem cortar outra saída.`;
  });

  constructor() {
    effect(() => {
      const companyId = this.companyId();
      this.refresh();
      untracked(() => this.load(companyId));
    });
  }

  load(companyId = this.companyId()): void {
    this.loading.set(true);
    this.error.set(null);
    forkJoin({ summary: this.service.freeBalance(companyId), setting: this.service.taxSetting(companyId) })
      .subscribe({
        next: ({ summary, setting }) => {
          this.summary.set(summary);
          this.setting.set(setting);
          this.mode.set(setting.mode);
          this.amount.set(setting.amount === null ? '' : String(setting.amount).replace('.', ','));
          this.dueDay.set(String(setting.dueDay));
          this.editing.set(!setting.configured);
          this.loading.set(false);
        },
        error: () => {
          this.loading.set(false);
          this.error.set('Não foi possível calcular o saldo livre.');
        },
      });
  }

  saveSetting(): void {
    const amount = parseMoney(this.amount());
    const dueDay = Number(this.dueDay());
    if (amount === null || !Number.isInteger(dueDay) || dueDay < 1 || dueDay > 28) {
      this.error.set('Informe o valor do DAS e um vencimento entre 1 e 28.');
      return;
    }
    this.service.saveTaxSetting(this.companyId(), { mode: this.mode(), amount, dueDay }).subscribe({
      next: () => this.load(),
      error: () => this.error.set('Não foi possível salvar o DAS.'),
    });
  }

  markPaid(competence: string): void {
    this.service.markTaxPaid(this.companyId(), competence).subscribe({
      next: () => this.load(),
      error: () => this.error.set('Não foi possível marcar o DAS como pago.'),
    });
  }

  ask(): void {
    const value = parseMoney(this.spendValue());
    if (value === null || value <= 0 || !this.spendDate()) {
      this.error.set('Informe o valor e o dia do gasto.');
      return;
    }
    this.error.set(null);
    this.asking.set(true);
    this.service.simulate(this.companyId(), value, this.spendDate()).subscribe({
      next: answer => {
        this.answer.set(answer);
        this.asking.set(false);
      },
      error: () => {
        this.asking.set(false);
        this.error.set('Escolha um dia entre hoje e os próximos 90 dias.');
      },
    });
  }

  read(event: Event): string {
    return (event.target as HTMLInputElement).value;
  }
}

// "1.200,50", "3.000", "1200.50" ou "86" -> numero; texto invalido -> null.
// Sem virgula, ponto seguido de 3 digitos e milhar (3.000); senao e centavo (1200.50).
export function parseMoney(raw: string): number | null {
  const text = raw.trim().replace(/^r\$\s*/i, '');
  if (!/^\d[\d.,]*$/.test(text)) return null;
  const thousands = /\.\d{3}$/.test(text);
  const plain = text.includes(',') ? text.replace(/\./g, '').replace(',', '.')
    : thousands ? text.replace(/\./g, '') : text;
  const value = Number(plain);
  return Number.isFinite(value) ? value : null;
}
