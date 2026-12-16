import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { ApiResponse } from '../../models/api-response.model';
import { environment } from '../../../environments/environment';
import {
  FreeBalance,
  QuickEntryDraft,
  ReconcileResult,
  SpendAnswer,
  StatementResult,
  TaxSetting,
  TaxSettingRequest,
} from './owner-tools.model';

// Chamadas das ferramentas do dono: cofrinho do imposto, saldo livre, "posso gastar?",
// lancamento de uma linha, conferencia de saldo e extrato.
@Injectable({ providedIn: 'root' })
export class OwnerToolsService {
  private http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  taxSetting(companyId: number): Observable<TaxSetting> {
    return this.unwrap(this.http.get<ApiResponse<TaxSetting>>(`${this.api}/tax-settings/company/${companyId}`));
  }

  saveTaxSetting(companyId: number, request: TaxSettingRequest): Observable<TaxSetting> {
    return this.unwrap(this.http.put<ApiResponse<TaxSetting>>(`${this.api}/tax-settings/company/${companyId}`, request));
  }

  markTaxPaid(companyId: number, competence: string): Observable<TaxSetting> {
    return this.unwrap(this.http.post<ApiResponse<TaxSetting>>(
      `${this.api}/tax-settings/company/${companyId}/paid?competence=${competence}`, null));
  }

  freeBalance(companyId: number): Observable<FreeBalance> {
    return this.unwrap(this.http.get<ApiResponse<FreeBalance>>(`${this.api}/free-balance/company/${companyId}`));
  }

  simulate(companyId: number, value: number, date: string): Observable<SpendAnswer> {
    return this.unwrap(this.http.post<ApiResponse<SpendAnswer>>(
      `${this.api}/free-balance/company/${companyId}/simulate`, { value, date }));
  }

  parseQuickEntry(companyId: number, text: string): Observable<QuickEntryDraft> {
    return this.unwrap(this.http.post<ApiResponse<QuickEntryDraft>>(
      `${this.api}/quick-entry/company/${companyId}/parse`, { text }));
  }

  reconcile(companyId: number, accountId: number, realBalance: number): Observable<ReconcileResult> {
    return this.unwrap(this.http.post<ApiResponse<ReconcileResult>>(
      `${this.api}/account-check/company/${companyId}/accounts/${accountId}/reconcile`, { realBalance }));
  }

  matchStatement(companyId: number, accountId: number, text: string): Observable<StatementResult> {
    return this.unwrap(this.http.post<ApiResponse<StatementResult>>(
      `${this.api}/account-check/company/${companyId}/accounts/${accountId}/statement`, { text }));
  }

  private unwrap<T>(request: Observable<ApiResponse<T>>): Observable<T> {
    return request.pipe(map(response => response.dados));
  }
}
