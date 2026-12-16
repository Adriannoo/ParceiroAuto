import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { OwnerToolsService } from './owner-tools.service';

describe('OwnerToolsService', () => {
  let http: HttpTestingController;
  let service: OwnerToolsService;
  const base = environment.apiUrl;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    service = TestBed.inject(OwnerToolsService);
  });

  afterEach(() => http.verify());

  it('usa as rotas do cofrinho, do saldo livre e da conferencia', () => {
    const calls: [() => void, string, string, unknown][] = [
      [() => service.taxSetting(7).subscribe(), 'GET', `${base}/tax-settings/company/7`, null],
      [() => service.saveTaxSetting(7, { mode: 'FIXO', amount: 86.05, dueDay: 20 }).subscribe(), 'PUT',
        `${base}/tax-settings/company/7`, { mode: 'FIXO', amount: 86.05, dueDay: 20 }],
      [() => service.markTaxPaid(7, '2026-11').subscribe(), 'POST', `${base}/tax-settings/company/7/paid?competence=2026-11`, null],
      [() => service.freeBalance(7).subscribe(), 'GET', `${base}/free-balance/company/7`, null],
      [() => service.simulate(7, 3000, '2026-12-20').subscribe(), 'POST', `${base}/free-balance/company/7/simulate`,
        { value: 3000, date: '2026-12-20' }],
      [() => service.parseQuickEntry(7, 'luz 180').subscribe(), 'POST', `${base}/quick-entry/company/7/parse`,
        { text: 'luz 180' }],
      [() => service.reconcile(7, 3, 100).subscribe(), 'POST', `${base}/account-check/company/7/accounts/3/reconcile`,
        { realBalance: 100 }],
      [() => service.matchStatement(7, 3, 'x').subscribe(), 'POST', `${base}/account-check/company/7/accounts/3/statement`,
        { text: 'x' }],
    ];
    for (const [call, method, url, body] of calls) {
      call();
      const request = http.expectOne(url);
      expect(request.request.method).toBe(method);
      expect(request.request.body).toEqual(body);
      request.flush({ dados: {} });
    }
  });
});
