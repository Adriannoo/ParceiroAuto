import { provideRouter } from '@angular/router';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { CompanyService } from '../companies/company.service';
import { TransactionService } from '../transactions/transaction.service';
import { RecurrenceRuleService } from '../transactions/recurrence-rule.service';
import { TransactionCategoryService } from '../transactions/transaction-category.service';
import { CashForecastService } from './cash-forecast/cash-forecast.service';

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
    localStorage.setItem('parceiro-auto:current-company-id', '7');
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: RecurrenceRuleService, useValue: { listNextRecurringByCompany: () => of([]) } },
        { provide: TransactionCategoryService, useValue: { listCategoriesByCompany: () => of([]) } },
        { provide: CompanyService, useValue: { list: () => of([]) } },
        { provide: CashForecastService, useValue: { forecast: () => of([]), generated: () => of([]) } },
        { provide: TransactionService, useValue: { listByCompany: () => of([]) } },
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
    localStorage.clear();
  });
});
