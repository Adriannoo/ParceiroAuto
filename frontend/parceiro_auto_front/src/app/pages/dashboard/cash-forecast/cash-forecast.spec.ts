import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { CashForecast } from './cash-forecast';
import { CashForecastService } from './cash-forecast.service';
import { AccountForecast, GeneratedTransaction } from './cash-forecast.model';

const sicoob: AccountForecast = {
  bankAccountId: 1,
  bankName: 'Sicoob',
  defaultAccount: true,
  currentBalance: 4860,
  lowestBalance: -1240,
  lowestBalanceDate: '2027-01-05',
  firstNegativeDate: '2027-01-05',
  days: [
    { date: '2026-12-15', balance: 4860 },
    { date: '2027-01-05', balance: -1240 },
  ],
  movements: [
    { date: '2027-01-05', description: 'Aluguel do ponto', type: 'SAIDA', value: 3800 },
    { date: '2027-01-05', description: 'Simples Nacional', type: 'SAIDA', value: 1150 },
    { date: '2027-01-05', description: 'Internet', type: 'SAIDA', value: 119.9 },
    { date: '2027-01-02', description: 'Repasse iFood', type: 'ENTRADA', value: 900 },
    { date: '2027-02-05', description: 'Aluguel do ponto', type: 'SAIDA', value: 3800 },
  ],
};

const caixa: AccountForecast = {
  ...sicoob,
  bankAccountId: 2,
  bankName: 'Caixa',
  defaultAccount: false,
  lowestBalance: 300,
  lowestBalanceDate: '2026-12-20',
  firstNegativeDate: null,
  days: [{ date: '2026-12-15', balance: 500 }],
  movements: [],
};

const aluguel: GeneratedTransaction = {
  transactionId: 99,
  description: 'Aluguel do ponto',
  type: 'SAIDA',
  value: 3800,
  date: '2026-12-05',
  frequency: 'MONTHLY',
};

describe('CashForecast', () => {
  let fixture: ComponentFixture<CashForecast>;
  let service: { forecast: ReturnType<typeof vi.fn>; generated: ReturnType<typeof vi.fn> };

  async function render(): Promise<HTMLElement> {
    await TestBed.configureTestingModule({
      imports: [CashForecast],
      providers: [{ provide: CashForecastService, useValue: service }],
    }).compileComponents();
    fixture = TestBed.createComponent(CashForecast);
    fixture.componentRef.setInput('companyId', 7);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  beforeEach(() => {
    service = {
      forecast: vi.fn(() => of([caixa, sicoob])),
      generated: vi.fn(() => of([aluguel])),
    };
  });

  it('abre na conta padrao e avisa o primeiro dia negativo com as maiores saidas', async () => {
    const element = await render();

    expect(service.forecast).toHaveBeenCalledWith(7);
    const alert = element.querySelector('.forecast-alert')?.textContent ?? '';
    expect(alert).toContain('05/01 o saldo fica em');
    expect(alert).toContain('1.240,00');
    expect(alert).toContain('Aluguel do ponto');
    expect(alert).toContain('Simples Nacional');
    expect(alert).not.toContain('Internet');
    expect(element.querySelector('circle.marker')).not.toBeNull();
  });

  it('lista os lancamentos gerados pela recorrencia', async () => {
    const element = await render();

    const item = element.querySelector('.generated li')?.textContent ?? '';
    expect(item).toContain('Aluguel do ponto');
    expect(item).toContain('mensal');
  });

  it('troca de conta e mostra o menor saldo quando nao ha dia negativo', async () => {
    const element = await render();

    fixture.componentInstance.selectAccount('2');
    fixture.detectChanges();

    expect(element.querySelector('.forecast-alert')).toBeNull();
    expect(element.querySelector('.forecast-ok')?.textContent).toContain('20/12');
    expect(fixture.componentInstance.causes()).toEqual([]);
  });

  it('sem contas pede o cadastro de uma conta', async () => {
    service.forecast = vi.fn(() => of([]));
    service.generated = vi.fn(() => of([]));
    const element = await render();

    expect(element.textContent).toContain('Cadastre uma conta bancária');
    expect(element.textContent).toContain('Nenhum lançamento automático');
    expect(fixture.componentInstance.negativeBalance()).toBe(0);
  });

  it('mostra erro quando a previsao falha', async () => {
    service.forecast = vi.fn(() => throwError(() => new Error('500')));
    const element = await render();

    expect(element.textContent).toContain('Não foi possível calcular a previsão de saldo.');
  });
});
