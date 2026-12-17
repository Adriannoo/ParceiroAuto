import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { Observable, firstValueFrom, of } from 'rxjs';
import { vi } from 'vitest';

import { CompanyService } from '../pages/companies/company.service';
import { CurrentCompanyService } from '../services/current-company.service';
import { companyRequiredGuard } from './company-required.guard';

describe('Rotas que precisam de empresa', () => {
  const list = vi.fn();

  beforeEach(() => {
    list.mockReset();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), { provide: CompanyService, useValue: { list } }],
    });
  });

  const run = () =>
    TestBed.runInInjectionContext(() =>
      companyRequiredGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );

  it('sem empresa volta para a visão geral; com empresa deixa passar', () => {
    const context = TestBed.inject(CurrentCompanyService);
    context.setCompanyCount(0);
    expect(TestBed.inject(Router).serializeUrl(run() as UrlTree)).toBe('/dashboard');

    context.setCompanyCount(2);
    expect(run()).toBe(true);
    expect(list).not.toHaveBeenCalled();
  });

  it('entrando direto pela URL, pergunta ao servidor e conta só as ativas', async () => {
    list.mockReturnValue(of([{ id: 1, active: false }]));
    const result = await firstValueFrom(run() as Observable<boolean | UrlTree>);

    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/dashboard');
    expect(TestBed.inject(CurrentCompanyService).companyCount()).toBe(0);
  });
});
