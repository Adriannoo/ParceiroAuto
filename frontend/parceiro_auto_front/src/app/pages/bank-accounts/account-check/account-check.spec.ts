import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AccountCheck } from './account-check';
import { OwnerToolsService } from '../../owner-tools/owner-tools.service';
import { BankAccountService } from '../bank-account.service';
import { TransactionService } from '../../transactions/transaction.service';
import { TransactionCategoryService } from '../../transactions/transaction-category.service';
import { StatementResult } from '../../owner-tools/owner-tools.model';

const statement: StatementResult = {
  bankAccountId: 3, read: 3, found: 1,
  items: [
    { date: '2026-12-05', description: 'PIX POSTO', type: 'SAIDA', value: 120, status: 'ENCONTRADO',
      transactionId: 1, transactionCategoryId: null, categoryName: null, method: null },
    { date: '2026-12-06', description: 'Posto Shell', type: 'SAIDA', value: 55, status: 'NOVO',
      transactionId: null, transactionCategoryId: 10, categoryName: 'Combustível', method: 'CARTAO' },
    { date: '2026-12-07', description: 'Venda', type: 'ENTRADA', value: 300, status: 'NOVO',
      transactionId: null, transactionCategoryId: null, categoryName: null, method: null },
  ],
};

describe('AccountCheck', () => {
  let fixture: ComponentFixture<AccountCheck>;
  let tools: Record<string, ReturnType<typeof vi.fn>>;
  let transactions: { create: ReturnType<typeof vi.fn> };
  let accounts: { findById: ReturnType<typeof vi.fn> };

  async function render(params: Record<string, string> = { id: '3' }, query: Record<string, string> = { companyId: '7' }) {
    await TestBed.configureTestingModule({
      imports: [AccountCheck],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(params),
          queryParamMap: convertToParamMap(query) } } },
        { provide: OwnerToolsService, useValue: tools },
        { provide: BankAccountService, useValue: accounts },
        { provide: TransactionService, useValue: transactions },
        { provide: TransactionCategoryService, useValue: { listCategoriesByCompany: () => of([
          { id: 10, companyId: 7, name: 'Combustível', type: 'SAIDA', active: true },
          { id: 21, companyId: 7, name: 'Vendas', type: 'ENTRADA', active: true },
          { id: 22, companyId: 7, name: 'Antiga', type: 'ENTRADA', active: false },
        ]) } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(AccountCheck);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    localStorage.clear();
    tools = { reconcile: vi.fn(), matchStatement: vi.fn(() => of(statement)) };
    transactions = { create: vi.fn(() => of({})) };
    accounts = { findById: vi.fn(() => of({ id: 3, bankName: 'Sicoob', balance: 2760, companyId: 7 })) };
  });

  it('confere o saldo e explica a diferenca com as pistas', async () => {
    const component = await render();
    tools['reconcile'].mockReturnValueOnce(of({ bankAccountId: 3, systemBalance: 2760, realBalance: 2880,
      difference: 120, hints: [
        { kind: 'DUPLICADO', description: 'Gasolina', value: 120, date: '2026-12-10', transactionId: 6 },
        { kind: 'FALTA_RECORRENCIA', description: 'Mensalidade', value: 120, date: null, transactionId: null },
        { kind: 'SINAL_TROCADO', description: 'Venda', value: 60, date: '2026-12-01', transactionId: 7 },
        { kind: 'CONFERIR_LANCAMENTO', description: 'Luz', value: 120, date: '2026-12-02', transactionId: 8 },
      ] }));

    component.realBalance.set('2.880,00');
    component.reconcile();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(tools['reconcile']).toHaveBeenCalledWith(7, 3, 2880);
    expect(text).toContain('Conferir Sicoob');
    expect(text).toContain('o banco tem mais que o sistema');
    expect(text).toContain('“Gasolina” de 10/12 (R$');
    expect(text).toContain('aparece duas vezes');
    expect(text).toContain('Falta lançar “Mensalidade”');
    expect(text).toContain('tipo trocado');
    expect(text).toContain('aconteceu mesmo no banco?');
  });

  it('saldo igual, saldo negativo sem pistas e texto invalido', async () => {
    const component = await render();
    tools['reconcile'].mockReturnValueOnce(of({ bankAccountId: 3, systemBalance: 1, realBalance: 1, difference: 0, hints: [] }));
    component.realBalance.set('1');
    component.reconcile();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Bateu.');

    tools['reconcile'].mockReturnValueOnce(of({ bankAccountId: 3, systemBalance: 10, realBalance: -5, difference: -15, hints: [] }));
    component.realBalance.set('-5');
    component.reconcile();
    fixture.detectChanges();
    expect(tools['reconcile']).toHaveBeenLastCalledWith(7, 3, -5);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('o banco tem menos');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Nenhuma pista');

    tools['reconcile'].mockReturnValueOnce(throwError(() => new Error('500')));
    component.reconcile();
    expect(component.error()).toContain('Não foi possível conferir');

    component.realBalance.set('abc');
    component.reconcile();
    expect(component.error()).toContain('Informe o saldo');
  });

  it('confere o extrato, lanca o que falta e ignora o resto', async () => {
    const component = await render();
    component.matchStatement();
    expect(tools['matchStatement']).not.toHaveBeenCalled();

    component.statementText.set('05/12/2026;PIX POSTO;-120,00');
    component.matchStatement();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('1 de 3 linhas já estavam lançadas');

    const [fuel, sale] = component.pending();
    expect(component.optionsFor(sale).map(option => option.id)).toEqual([21]);
    component.launch(sale);
    expect(transactions.create).not.toHaveBeenCalled();

    component.launch(fuel);
    expect(transactions.create).toHaveBeenCalledWith(expect.objectContaining({
      bankAccountId: 3, transactionCategoryId: 10, value: 55, method: 'CARTAO', date: '2026-12-06' }));
    component.chooseCategory(sale, '21');
    component.ignore(component.pending()[1]);
    fixture.detectChanges();
    expect(component.pending().map(row => row.state)).toEqual(['lancado', 'ignorado']);
    expect(component.pending()[1].categoryId).toBe(21);
  });

  it('erros do extrato e do lancamento aparecem na tela', async () => {
    const component = await render();
    tools['matchStatement'] = vi.fn(() => throwError(() => new Error('400')));
    component.statementText.set('nada');
    component.matchStatement();
    expect(component.error()).toContain('Nenhuma linha reconhecida');

    tools['matchStatement'] = vi.fn(() => of(statement));
    transactions.create = vi.fn(() => throwError(() => new Error('400')));
    component.matchStatement();
    const sale = { ...component.pending()[1], categoryId: 21 };
    component.launch(sale);
    expect(component.error()).toContain('Não foi possível lançar “Venda”');
  });

  it('le o arquivo escolhido e trata conta inexistente', async () => {
    accounts.findById = vi.fn(() => throwError(() => new Error('404')));
    const component = await render();
    expect(component.error()).toBe('Conta não encontrada.');

    const file = new File(['05/12/2026;PIX;-1,00'], 'extrato.csv');
    await component.loadFile({ target: { files: [file] } } as unknown as Event);
    expect(component.statementText()).toContain('PIX');
    await component.loadFile({ target: { files: [] } } as unknown as Event);
  });

  it('sem empresa nem conta na rota nao chama o backend', async () => {
    await render({}, {});
    expect(accounts.findById).not.toHaveBeenCalled();
    expect(fixture.componentInstance.error()).toBe('Conta não encontrada.');
  });
});
