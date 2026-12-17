import { Component, effect, untracked, inject, signal, computed } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { TransactionService } from '../transactions/transaction.service';
import { RecurrenceRuleService } from '../transactions/recurrence-rule.service';
import { TransactionCategoryService } from '../transactions/transaction-category.service';
import { RecurringTransaction, Transaction, TransactionCategory } from '../transactions/transaction.model';
import { CurrentCompanyService } from '../../services/current-company.service';
import { sumMoney } from '../../shared/money';
import { CashForecast } from './cash-forecast/cash-forecast';
import { FreeBalance } from './free-balance/free-balance';
import { QuickEntry } from './quick-entry/quick-entry';
import { FirstStep, FirstSteps } from './first-steps/first-steps';
import { BankAccountService } from '../bank-accounts/bank-account.service';

interface MonthlyBar {
  label: string;
  income: number;
  expenses: number;
  incomeHeight: number;
  expenseHeight: number;
}

interface CategorySlice {
  label: string;
  total: number;
  percentage: number;
}

@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, CashForecast, FreeBalance, QuickEntry, FirstSteps],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class Dashboard {
  private transactionService = inject(TransactionService);
  private recurrenceService = inject(RecurrenceRuleService);
  private categoryService = inject(TransactionCategoryService);
  private currentCompanyService = inject(CurrentCompanyService);
  private bankAccountService = inject(BankAccountService);

  all = signal<Transaction[]>([]);
  categories = signal<TransactionCategory[]>([]);
  recurring = signal<RecurringTransaction[]>([]);
  /** Quantas contas a empresa tem; null enquanto carrega. */
  accountCount = signal<number | null>(null);
  loading = signal(false);
  error = signal<string | null>(null);

  companyId = this.currentCompanyService.currentCompanyId;

  /** Sobe a cada lancamento feito pelo painel: recarrega os cards sem piscar a tela. */
  version = signal(0);
  private loadedCompanyId: number | null = null;

  today = new Date().toLocaleDateString('pt-BR', {
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

  /** Current month in YYYY-MM format, used to filter transactions. */
  private currentMonth = new Date().toISOString().slice(0, 7);

  constructor() {
    effect(onCleanup => {
      const companyId = this.companyId();
      this.version();
      untracked(() => {
        const refreshing = companyId !== null && companyId === this.loadedCompanyId;
        this.loadedCompanyId = companyId;
        this.error.set(null);
        if (!refreshing) {
          this.all.set([]);
          this.categories.set([]);
          this.recurring.set([]);
          this.accountCount.set(null);
        }
        this.loading.set(false);
        if (!companyId) return;
        this.loading.set(!refreshing);
        const subscription = forkJoin({
          transactions: this.transactionService.listByCompany(companyId),
          categories: this.categoryService.listCategoriesByCompany(companyId, true),
          recurring: this.recurrenceService.listNextRecurringByCompany(companyId, 3),
          accounts: this.bankAccountService.listByCompany(companyId),
        }).subscribe({
          next: ({ transactions, categories, recurring, accounts }) => {
            if (this.companyId() !== companyId) return;
            // Num recarregamento (depois de lançar), marca o que chegou agora.
            const known = new Set(this.all().map((m) => m.id));
            this.freshIds.set(refreshing ? new Set(transactions.filter((m) => !known.has(m.id)).map((m) => m.id)) : new Set());
            this.all.set(transactions);
            this.categories.set(categories);
            this.recurring.set(recurring);
            this.accountCount.set(accounts.length);
            this.loading.set(false);
          },
          error: () => {
            this.loading.set(false);
            this.error.set('Não foi possível carregar os indicadores da empresa atual.');
          },
        });
        onCleanup(() => subscription.unsubscribe());
      });
    });
  }

  /** Lançamentos que chegaram no último recarregamento: entram em Recentes com uma marca. */
  freshIds = signal<ReadonlySet<number>>(new Set());

  /**
   * Em que passo do começo a pessoa está: 1 sem empresa, 2 sem conta, 3 sem lançamento.
   * null quando o começo já foi feito (ou enquanto os dados não chegaram).
   */
  firstStep = computed<FirstStep | null>(() => {
    if (!this.companyId()) return 1;
    const accounts = this.accountCount();
    if (accounts === null) return null;
    if (accounts === 0) return 2;
    return this.transactions().length === 0 ? 3 : null;
  });

  refresh(): void {
    this.version.update(value => value + 1);
  }

  transactions = computed(() => {
    const filter = this.companyId();
    return filter === null ? [] : this.all().filter((m) => m.companyId === filter);
  });

  monthlyTransactions = computed(() =>
    this.transactions().filter((m) => m.date.startsWith(this.currentMonth)),
  );

  monthlyIncome = computed(() => this.sumByType(this.monthlyTransactions(), 'ENTRADA'));
  monthlyExpenses = computed(() => this.sumByType(this.monthlyTransactions(), 'SAIDA'));
  monthlyResult = computed(() => sumMoney([this.monthlyIncome(), -this.monthlyExpenses()]));

  accumulatedBalance = computed(
    () => sumMoney([this.sumByType(this.transactions(), 'ENTRADA'), -this.sumByType(this.transactions(), 'SAIDA')]),
  );

  /** Quanto da entrada do mês sobrou, em %. */
  monthlyMargin = computed(() => {
    const income = this.monthlyIncome();
    return income === 0 ? 0 : Math.round((this.monthlyResult() / income) * 100);
  });

  monthLabel = (() => {
    const name = new Date().toLocaleDateString('pt-BR', { month: 'long' });
    return name.charAt(0).toUpperCase() + name.slice(1);
  })();

  averageIncome = computed(() => {
    const income = this.monthlyTransactions().filter((m) => m.type === 'ENTRADA');
    return income.length === 0 ? 0 : this.monthlyIncome() / income.length;
  });

  /** Last six months, with bar heights normalized to the maximum value. */
  evolution = computed<MonthlyBar[]>(() => {
    const months: { key: string; label: string }[] = [];
    const reference = new Date();

    for (let i = 5; i >= 0; i--) {
      const d = new Date(reference.getFullYear(), reference.getMonth() - i, 1);
      months.push({
        key: `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`,
        label: d.toLocaleDateString('pt-BR', { month: 'short' }).replace('.', ''),
      });
    }

    const raw = months.map(({ key, label }) => {
      const periodTransactions = this.transactions().filter((m) => m.date.startsWith(key));
      return {
        label,
        income: this.sumByType(periodTransactions, 'ENTRADA'),
        expenses: this.sumByType(periodTransactions, 'SAIDA'),
      };
    });

    const maximum = Math.max(...raw.flatMap((b) => [b.income, b.expenses]), 1);

    return raw.map((b) => ({
      ...b,
      incomeHeight: Math.round((b.income / maximum) * 100),
      expenseHeight: Math.round((b.expenses / maximum) * 100),
    }));
  });

  expensesByCategory = computed<CategorySlice[]>(() => {
    const expenses = this.monthlyTransactions().filter((m) => m.type === 'SAIDA');
    const total = sumMoney(expenses.map((m) => m.value));
    const counts = new Map<string, number>();

    for (const m of expenses) {
      const category = this.categoryName(m);
      counts.set(category, (counts.get(category) ?? 0) + m.value);
    }

    return [...counts.entries()]
      .map(([label, value]) => ({
        label,
        total: value,
        percentage: total === 0 ? 0 : Math.round((value / total) * 100),
      }))
      .sort((a, b) => b.total - a.total)
      .slice(0, 5);
  });

  recent = computed(() =>
    [...this.transactions()]
      .sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id)
      .slice(0, 5),
  );

  private sumByType(list: Transaction[], type: 'ENTRADA' | 'SAIDA'): number {
    return sumMoney(list.filter((m) => m.type === type).map((m) => m.value));
  }

  categoryName(transaction: Transaction): string {
    return this.categories().find((category) => category.id === transaction.transactionCategoryId)?.name ?? 'Categoria removida';
  }

  formatCurrency(value: number): string {
    return value.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
  }

  date(iso: string): string {
    const [, month, day] = iso.split('-');
    return `${day}/${month}`;
  }
}
