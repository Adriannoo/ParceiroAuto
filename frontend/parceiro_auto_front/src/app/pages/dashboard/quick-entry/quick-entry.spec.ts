import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { QuickEntry } from './quick-entry';
import { OwnerToolsService } from '../../owner-tools/owner-tools.service';
import { TransactionService } from '../../transactions/transaction.service';
import { TransactionCategoryService } from '../../transactions/transaction-category.service';
import { QuickEntryDraft } from '../../owner-tools/owner-tools.model';

const ready: QuickEntryDraft = {
  description: 'Gasolina', value: 120, date: '2026-12-15', type: 'SAIDA', method: 'CARTAO',
  bankAccountId: 1, bankName: 'Sicoob', transactionCategoryId: 10, categoryName: 'Combustível', missing: [],
};

describe('QuickEntry', () => {
  let fixture: ComponentFixture<QuickEntry>;
  let tools: { parseQuickEntry: ReturnType<typeof vi.fn> };
  let transactions: { create: ReturnType<typeof vi.fn> };
  let categories: { listCategoriesByCompany: ReturnType<typeof vi.fn> };

  async function render(): Promise<QuickEntry> {
    await TestBed.configureTestingModule({
      imports: [QuickEntry],
      providers: [
        { provide: OwnerToolsService, useValue: tools },
        { provide: TransactionService, useValue: transactions },
        { provide: TransactionCategoryService, useValue: categories },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(QuickEntry);
    fixture.componentRef.setInput('companyId', 7);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    tools = { parseQuickEntry: vi.fn(() => of(ready)) };
    transactions = { create: vi.fn(() => of({})) };
    categories = {
      listCategoriesByCompany: vi.fn(() => of([
        { id: 20, companyId: 7, name: 'Luz', type: 'SAIDA', active: true },
        { id: 21, companyId: 7, name: 'Vendas', type: 'ENTRADA', active: true },
        { id: 22, companyId: 7, name: 'Antiga', type: 'SAIDA', active: false },
      ])),
    };
  });

  it('monta o rascunho e lanca pela rota normal avisando o painel', async () => {
    const component = await render();
    const saved = vi.fn();
    component.saved.subscribe(saved);

    component.text.set('gasolina 120 ontem');
    component.parse();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Combustível');
    expect(component.methodLabel(ready)).toBe('Cartão');

    component.launch();
    expect(transactions.create).toHaveBeenCalledWith({
      companyId: 7, bankAccountId: 1, transactionCategoryId: 10, type: 'SAIDA', description: 'Gasolina',
      value: 120, date: '2026-12-15', method: 'CARTAO',
    });
    expect(saved).toHaveBeenCalled();
    expect(component.message()).toContain('Lançado: Gasolina');
    expect(component.draft()).toBeNull();
  });

  it('sem categoria no historico deixa escolher uma ativa do mesmo tipo', async () => {
    tools.parseQuickEntry = vi.fn(() => of({ ...ready, transactionCategoryId: null, categoryName: null,
      missing: ['categoria'] }));
    const component = await render();

    component.text.set('luz 180');
    component.parse();
    fixture.detectChanges();
    expect(component.options().map(option => option.id)).toEqual([20]);
    expect(component.blocking()).toEqual(['categoria']);
    component.launch();
    expect(transactions.create).not.toHaveBeenCalled();

    component.chosenCategoryId.set(20);
    expect(component.blocking()).toEqual([]);
    component.launch();
    expect(transactions.create).toHaveBeenCalledWith(expect.objectContaining({ transactionCategoryId: 20 }));
  });

  it('avisa o que falta, ignora texto vazio, cancela e mostra erros', async () => {
    tools.parseQuickEntry = vi.fn(() => of({ ...ready, value: null, missing: ['valor'] }));
    const component = await render();

    component.parse();
    expect(tools.parseQuickEntry).not.toHaveBeenCalled();

    component.text.set('gasolina');
    component.parse();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Falta: valor');
    component.cancel();
    expect(component.draft()).toBeNull();

    tools.parseQuickEntry = vi.fn(() => throwError(() => new Error('400')));
    component.parse();
    expect(component.error()).toContain('Não consegui ler');

    tools.parseQuickEntry = vi.fn(() => of(ready));
    transactions.create = vi.fn(() => throwError(() => new Error('400')));
    component.parse();
    component.launch();
    expect(component.error()).toContain('Não foi possível lançar');
  });
});
