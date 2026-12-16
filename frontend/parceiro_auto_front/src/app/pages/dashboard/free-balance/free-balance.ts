import { Component, DestroyRef, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { Subscription, forkJoin } from 'rxjs';
import { OwnerToolsService } from '../../owner-tools/owner-tools.service';
import { FreeBalance as FreeBalanceData, SpendAnswer, TaxMode, TaxSetting } from '../../owner-tools/owner-tools.model';
import { brl, dayMonth, monthName, todayIso } from '../../../shared/format';
import { prefersReducedMotion } from '../../../shared/motion';

const COUNT_MS = 600;
const TICK_MS = 400;

// Card do painel: saldo livre (o que sobra depois do imposto guardado) e o "posso gastar?".
@Component({
  selector: 'app-free-balance',
  templateUrl: './free-balance.html',
  styleUrl: './free-balance.scss',
})
export class FreeBalance {
  private service = inject(OwnerToolsService);
  private destroyRef = inject(DestroyRef);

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

  /** Valor que o número grande mostra agora: conta até o saldo novo quando ele muda. */
  shown = signal<number | null>(null);
  /** Quanto o saldo livre mudou, mostrado ao lado do número e apagado em seguida. */
  delta = signal<{ text: string; up: boolean } | null>(null);
  /** Linha da soma que acabou de mudar, para ela se mexer (sobe se aumentou). */
  tick = signal<{ bank: '' | 'up' | 'down'; free: '' | 'up' | 'down' }>({ bank: '', free: '' });
  /** DAS sendo marcado como pago: a linha é riscada enquanto a resposta chega. */
  paying = signal<string | null>(null);
  private frame = 0;
  private tickTimer: ReturnType<typeof setTimeout> | undefined;
  private settleTimer: ReturnType<typeof setTimeout> | undefined;
  private loadSubscription?: Subscription;
  private loadedCompanyId: number | null = null;

  readonly brl = brl;
  readonly dayMonth = dayMonth;
  readonly monthName = monthName;

  /** DAS cujo mes ja comecou e que tem valor: e o que esta guardado hoje. */
  reservedDues = computed(() => {
    const month = todayIso().slice(0, 7);
    return (this.summary()?.dues ?? []).filter(due => due.competence <= month && due.amount > 0);
  });

  /** Saldo livre em partes, para o número grande: sinal, reais e centavos. */
  heroParts = computed(() => {
    const value = this.shown() ?? this.summary()?.freeBalance ?? 0;
    const [int, cents] = brl(Math.abs(value)).replace(/^R\$\s*/, '').split(',');
    return { sign: value < 0 ? '−' : '', int, cents: ',' + (cents ?? '00') };
  });

  /** A resposta em duas partes: o veredito curto ("Pode." / "Agora não:") e o resto. */
  answerParts = computed(() => {
    const text = this.answerText();
    const match = /^(Pode\.|Agora não:)\s*(.*)$/.exec(text);
    return match ? { head: match[1], rest: match[2] } : { head: '', rest: text };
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
      untracked(() => {
        // Outra empresa: começa do zero, sem contar de um saldo para o outro.
        if (companyId !== this.loadedCompanyId) this.resetFor(companyId);
        this.load(companyId);
      });
    });
    this.destroyRef.onDestroy(() => {
      this.loadSubscription?.unsubscribe();
      cancelAnimationFrame(this.frame);
      clearTimeout(this.tickTimer);
      clearTimeout(this.settleTimer);
    });
  }

  /** Mostra o saldo novo: na primeira vez direto; depois contando, com a diferença ao lado. */
  private present(previous: FreeBalanceData | null, next: FreeBalanceData): void {
    const from = this.shown();
    const to = next.freeBalance;
    if (from === null || from === to || prefersReducedMotion()) {
      this.shown.set(to);
      return;
    }
    const diff = to - from;
    this.delta.set({ text: `${diff > 0 ? '+' : '−'} ${brl(Math.abs(diff)).replace(/^R\$\s*/, '')}`, up: diff > 0 });
    const direction = (a: number, b: number) => (b > a ? 'up' : b < a ? 'down' : '') as '' | 'up' | 'down';
    this.tick.set({ bank: direction(previous?.bankBalance ?? 0, next.bankBalance), free: direction(from, to) });
    clearTimeout(this.tickTimer);
    this.tickTimer = setTimeout(() => this.tick.set({ bank: '', free: '' }), TICK_MS);

    cancelAnimationFrame(this.frame);
    const start = performance.now();
    const step = (now: number) => {
      const k = Math.min(1, (now - start) / COUNT_MS);
      const eased = 1 - Math.pow(1 - k, 3);
      this.shown.set(Math.round((from + diff * eased) * 100) / 100);
      if (k < 1) this.frame = requestAnimationFrame(step);
    };
    this.frame = requestAnimationFrame(step);
    // Aba em segundo plano pausa os quadros: o número nunca fica no valor antigo.
    clearTimeout(this.settleTimer);
    this.settleTimer = setTimeout(() => {
      cancelAnimationFrame(this.frame);
      this.shown.set(to);
    }, COUNT_MS + 100);
  }

  private resetFor(companyId: number): void {
    this.loadedCompanyId = companyId;
    cancelAnimationFrame(this.frame);
    clearTimeout(this.settleTimer);
    this.summary.set(null);
    this.shown.set(null);
    this.delta.set(null);
    this.answer.set(null);
    this.paying.set(null);
  }

  load(companyId = this.companyId()): void {
    // Só a resposta mais nova vale: a anterior (de outra empresa ou recarga) é descartada.
    this.loadSubscription?.unsubscribe();
    this.loading.set(true);
    this.error.set(null);
    this.loadSubscription = forkJoin({ summary: this.service.freeBalance(companyId), setting: this.service.taxSetting(companyId) })
      .subscribe({
        next: ({ summary, setting }) => {
          this.present(this.summary(), summary);
          this.summary.set(summary);
          this.paying.set(null);
          this.setting.set(setting);
          this.mode.set(setting.mode);
          this.amount.set(setting.amount === null ? '' : String(setting.amount).replace('.', ','));
          this.dueDay.set(String(setting.dueDay));
          this.editing.set(!setting.configured);
          this.loading.set(false);
        },
        error: () => {
          this.loading.set(false);
          this.paying.set(null);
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
    this.paying.set(competence);
    this.service.markTaxPaid(this.companyId(), competence).subscribe({
      next: () => this.load(),
      error: () => {
        this.paying.set(null);
        this.error.set('Não foi possível marcar o DAS como pago.');
      },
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
