import { Component, computed, inject, input, output, signal } from '@angular/core';
import { OwnerToolsService } from '../../owner-tools/owner-tools.service';
import { QuickEntryDraft } from '../../owner-tools/owner-tools.model';
import { TransactionService } from '../../transactions/transaction.service';
import { TransactionCategoryService } from '../../transactions/transaction-category.service';
import { TransactionCategory } from '../../transactions/transaction.model';
import { brl, dayMonth } from '../../../shared/format';

const METHOD_LABEL = { PIX: 'Pix', CARTAO: 'Cartão', DINHEIRO: 'Dinheiro' } as const;

// Lancamento de uma linha: "gasolina 120 ontem itau" vira um rascunho para conferir e lancar.
@Component({
  selector: 'app-quick-entry',
  templateUrl: './quick-entry.html',
  styleUrl: './quick-entry.scss',
})
export class QuickEntry {
  private tools = inject(OwnerToolsService);
  private transactions = inject(TransactionService);
  private categoriesService = inject(TransactionCategoryService);

  companyId = input.required<number>();
  saved = output<void>();

  text = signal('');
  draft = signal<QuickEntryDraft | null>(null);
  categories = signal<TransactionCategory[]>([]);
  chosenCategoryId = signal<number | null>(null);
  busy = signal(false);
  message = signal<string | null>(null);
  error = signal<string | null>(null);

  readonly brl = brl;
  readonly dayMonth = dayMonth;

  /** Categorias ativas do mesmo tipo do rascunho, para quando o historico nao achou uma. */
  options = computed(() => {
    const type = this.draft()?.type;
    return this.categories().filter(category => category.active && category.type === type);
  });

  categoryId = computed(() => this.draft()?.transactionCategoryId ?? this.chosenCategoryId());

  /** O que ainda impede de lancar (categoria pode ser escolhida aqui mesmo). */
  blocking = computed(() => {
    const draft = this.draft();
    if (!draft) return [];
    return draft.missing.filter(item => item !== 'categoria' || this.categoryId() === null);
  });

  methodLabel(draft: QuickEntryDraft): string {
    return METHOD_LABEL[draft.method];
  }

  parse(): void {
    const text = this.text().trim();
    if (!text) return;
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    this.chosenCategoryId.set(null);
    this.tools.parseQuickEntry(this.companyId(), text).subscribe({
      next: draft => {
        this.draft.set(draft);
        this.busy.set(false);
        if (draft.missing.includes('categoria') && this.categories().length === 0) {
          this.categoriesService.listCategoriesByCompany(this.companyId())
            .subscribe(categories => this.categories.set(categories));
        }
      },
      error: () => {
        this.busy.set(false);
        this.error.set('Não consegui ler essa frase.');
      },
    });
  }

  launch(): void {
    const draft = this.draft();
    const categoryId = this.categoryId();
    if (!draft || this.blocking().length || categoryId === null) return;
    this.busy.set(true);
    this.transactions.create({
      companyId: this.companyId(),
      bankAccountId: draft.bankAccountId!,
      transactionCategoryId: categoryId,
      type: draft.type,
      description: draft.description!,
      value: draft.value!,
      date: draft.date,
      method: draft.method,
    }).subscribe({
      next: () => {
        this.busy.set(false);
        this.message.set(`Lançado: ${draft.description} · ${brl(draft.value!)}`);
        this.draft.set(null);
        this.text.set('');
        this.saved.emit();
      },
      error: () => {
        this.busy.set(false);
        this.error.set('Não foi possível lançar. Confira a conta e a categoria.');
      },
    });
  }

  cancel(): void {
    this.draft.set(null);
  }

  read(event: Event): string {
    return (event.target as HTMLInputElement).value;
  }
}
