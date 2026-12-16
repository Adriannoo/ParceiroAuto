import { provideRouter } from '@angular/router';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { CompanyService } from '../companies/company.service';
import { TransactionService } from '../transactions/transaction.service';
import { RecurrenceRuleService } from '../transactions/recurrence-rule.service';
import { TransactionCategoryService } from '../transactions/transaction-category.service';
import { CashForecastService } from './cash-forecast/cash-forecast.service';
import { OwnerToolsService } from '../owner-tools/owner-tools.service';

const ownerTools = {
  freeBalance: () => of({ bankBalance: 0, taxReserved: 0, freeBalance: 0, taxConfigured: false, dues: [],
    lowestFreeBalance: null, lowestFreeDate: null }),
  taxSetting: () => of({ configured: false, mode: 'FIXO', amount: null, dueDay: 20, paidThrough: null }),
};

import { Dashboard } from './dashboard';

describe('Dashboard', () => {
  let component: Dashboard;
  let fixture: ComponentFixture<Dashboard>;

  beforeEach(async () => {
    // Outro spec pode deixar uma empresa atual gravada; o teste nao deve depender da ordem.
    localStorage.clear();
    await TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: RecurrenceRuleService, useValue: { listNextRecurringByCompany: () => of([]) } },
        { provide: TransactionCategoryService, useValue: { listCategoriesByCompany: () => of([]) } },
        { provide: CompanyService, useValue: { list: () => of([]) } },
        { provide: CashForecastService, useValue: { forecast: () => of([]), generated: () => of([]) } },
        { provide: OwnerToolsService, useValue: ownerTools },
        {
          provide: TransactionService,
          useValue: {
            list: () => of([]),
            listByCompany: () => of([]),
          },
        },
      ],
      imports: [Dashboard],
    }).compileComponents();

    fixture = TestBed.createComponent(Dashboard);
    component = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('com empresa atual carrega os indicadores e a previsao de saldo', async () => {
    const listByCompany = vi.fn(() => of([]));
    localStorage.setItem('parceiro-auto:current-company-id', '7');
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: RecurrenceRuleService, useValue: { listNextRecurringByCompany: () => of([]) } },
        { provide: TransactionCategoryService, useValue: { listCategoriesByCompany: () => of([]) } },
        { provide: CompanyService, useValue: { list: () => of([]) } },
        { provide: CashForecastService, useValue: { forecast: () => of([]), generated: () => of([]) } },
        { provide: OwnerToolsService, useValue: ownerTools },
        { provide: TransactionService, useValue: { listByCompany: listByCompany } },
      ],
      imports: [Dashboard],
    }).compileComponents();

    const withCompany = TestBed.createComponent(Dashboard);
    withCompany.detectChanges();
    await withCompany.whenStable();
    withCompany.detectChanges();

    const element = withCompany.nativeElement as HTMLElement;
    expect(withCompany.componentInstance.companyId()).toBe(7);
    expect(element.querySelector('app-cash-forecast')).not.toBeNull();
    expect(element.textContent).toContain('Cadastre uma conta bancária');
    expect(element.querySelector('app-free-balance')).not.toBeNull();
    expect(element.querySelector('app-quick-entry')).not.toBeNull();

    // Depois de um lancamento pelo painel, recarrega sem voltar ao spinner.
    withCompany.componentInstance.refresh();
    withCompany.detectChanges();
    expect(listByCompany).toHaveBeenCalledTimes(2);
    expect(withCompany.componentInstance.loading()).toBe(false);
    localStorage.clear();
  });
});
