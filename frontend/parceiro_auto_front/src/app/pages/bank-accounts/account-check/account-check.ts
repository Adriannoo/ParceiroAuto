import { Component, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { OwnerToolsService } from '../../owner-tools/owner-tools.service';
import { ReconcileHint, ReconcileResult, StatementItem } from '../../owner-tools/owner-tools.model';
import { BankAccountService } from '../bank-account.service';
import { BankAccount } from '../bank-account.model';
import { TransactionService } from '../../transactions/transaction.service';
import { TransactionCategoryService } from '../../transactions/transaction-category.service';
import { TransactionCategory } from '../../transactions/transaction.model';
import { CurrentCompanyService } from '../../../services/current-company.service';
import { brl, dayMonth } from '../../../shared/format';
import { parseMoney } from '../../dashboard/free-balance/free-balance';

interface Row extends StatementItem {
  key: number;
  categoryId: number | null;
  state: 'pendente' | 'lancado' | 'ignorado';
}

// Conferir a conta com o banco: pelo saldo (ao contrario) ou colando o extrato.
@Component({
  selector: 'app-account-check',
  imports: [RouterLink],
  templateUrl: './account-check.html',
  styleUrl: './account-check.scss',
})
export class AccountCheck {
  private route = inject(ActivatedRoute);
  private tools = inject(OwnerToolsService);
  private accounts = inject(BankAccountService);
  private transactions = inject(TransactionService);
  private categoriesService = inject(TransactionCategoryService);
  private currentCompany = inject(CurrentCompanyService);

  readonly accountId = Number(this.route.snapshot.paramMap.get('id'));
  readonly companyId = Number(this.route.snapshot.queryParamMap.get('companyId'))
    || this.currentCompany.currentCompanyId() || 0;

  account = signal<BankAccount | null>(null);
  categories = signal<TransactionCategory[]>([]);
  error = signal<string | null>(null);

  realBalance = signal('');
  result = signal<ReconcileResult | null>(null);

  statementText = signal('');
  rows = signal<Row[]>([]);
  read = signal(0);
  found = signal(0);
  busy = signal(false);

  readonly brl = brl;
  readonly dayMonth = dayMonth;

  pending = computed(() => this.rows().filter(row => row.status === 'NOVO'));

  constructor() {
    if (!this.companyId || !this.accountId) {
      this.error.set('Conta não encontrada.');
      return;
    }
    this.accounts.findById(this.companyId, this.accountId).subscribe({
      next: account => this.account.set(account),
      error: () => this.error.set('Conta não encontrada.'),
    });
    this.categoriesService.listCategoriesByCompany(this.companyId)
      .subscribe(categories => this.categories.set(categories.filter(category => category.active)));
  }

  reconcile(): void {
    const value = parseSigned(this.realBalance());
    if (value === null) {
      this.error.set('Informe o saldo como aparece no banco, por exemplo 4.320,15.');
      return;
    }
    this.error.set(null);
    this.tools.reconcile(this.companyId, this.accountId, value).subscribe({
      next: result => this.result.set(result),
      error: () => this.error.set('Não foi possível conferir o saldo.'),
    });
  }

  hintText(hint: ReconcileHint): string {
    const what = `“${hint.description}”${hint.date ? ` de ${dayMonth(hint.date)}` : ''} (${brl(hint.value)})`;
    switch (hint.kind) {
      case 'FALTA_RECORRENCIA':
        return `Falta lançar ${what}? É uma recorrência com o valor exato da diferença.`;
      case 'DUPLICADO':
        return `${what} aparece duas vezes.`;
      case 'SINAL_TROCADO':
        return `${what} pode ter entrado com o tipo trocado (entrada no lugar de saída, ou o contrário).`;
      default:
        return `${what} aconteceu mesmo no banco?`;
    }
  }

  async loadFile(event: Event): Promise<void> {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (file) this.statementText.set(await file.text());
  }

  matchStatement(): void {
    if (!this.statementText().trim()) return;
    this.busy.set(true);
    this.error.set(null);
    this.tools.matchStatement(this.companyId, this.accountId, this.statementText()).subscribe({
      next: result => {
        this.busy.set(false);
        this.read.set(result.read);
        this.found.set(result.found);
        this.rows.set(result.items.map((item, key) => ({
          ...item, key, categoryId: item.transactionCategoryId, state: 'pendente',
        })));
      },
      error: () => {
        this.busy.set(false);
        this.error.set('Nenhuma linha reconhecida. Use o arquivo OFX do banco ou linhas "data;descrição;valor".');
      },
    });
  }

  optionsFor(row: Row): TransactionCategory[] {
    return this.categories().filter(category => category.type === row.type);
  }

  chooseCategory(row: Row, value: string): void {
    this.update(row, { categoryId: Number(value) || null });
  }

  ignore(row: Row): void {
    this.update(row, { state: 'ignorado' });
  }

  launch(row: Row): void {
    if (row.categoryId === null) return;
    this.transactions.create({
      companyId: this.companyId,
      bankAccountId: this.accountId,
      transactionCategoryId: row.categoryId,
      type: row.type,
      description: row.description.slice(0, 255),
      value: row.value,
      date: row.date,
      method: row.method ?? 'PIX',
    }).subscribe({
      next: () => this.update(row, { state: 'lancado' }),
      error: () => this.error.set(`Não foi possível lançar “${row.description}”.`),
    });
  }

  text(event: Event): string {
    return (event.target as HTMLInputElement).value;
  }

  private update(row: Row, change: Partial<Row>): void {
    this.rows.update(rows => rows.map(item => (item.key === row.key ? { ...item, ...change } : item)));
  }
}

// Saldo pode ser negativo: "-1.200,50".
function parseSigned(raw: string): number | null {
  const text = raw.trim();
  const negative = text.startsWith('-');
  const value = parseMoney(negative ? text.slice(1) : text);
  return value === null ? null : negative ? -value : value;
}
