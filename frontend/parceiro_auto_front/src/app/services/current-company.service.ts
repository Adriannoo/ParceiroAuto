import { Injectable, signal } from '@angular/core';

const CURRENT_COMPANY_KEY = 'parceiro-auto:current-company-id';

@Injectable({ providedIn: 'root' })
export class CurrentCompanyService {
  private currentCompanyIdSignal = signal<number | null>(this.readStoredCompanyId());

  currentCompanyId = this.currentCompanyIdSignal.asReadonly();

  /** Quantas empresas ativas a pessoa tem; null até a lista chegar. */
  private companyCountSignal = signal<number | null>(null);
  companyCount = this.companyCountSignal.asReadonly();

  setCompanyCount(count: number): void {
    this.companyCountSignal.set(count);
  }

  setCurrentCompanyId(companyId: number | null): void {
    companyId = Number.isSafeInteger(companyId) && companyId! > 0 ? companyId : null;
    this.currentCompanyIdSignal.set(companyId);

    if (companyId === null) {
      localStorage.removeItem(CURRENT_COMPANY_KEY);
      return;
    }

    localStorage.setItem(CURRENT_COMPANY_KEY, String(companyId));
  }

  ensureCompany(companyIds: number[]): void {
    companyIds = companyIds.filter(id => Number.isSafeInteger(id) && id > 0);
    const current = this.currentCompanyIdSignal();

    if (current && companyIds.includes(current)) {
      return;
    }

    this.setCurrentCompanyId(companyIds[0] ?? null);
  }

  private readStoredCompanyId(): number | null {
    const value = Number(localStorage.getItem(CURRENT_COMPANY_KEY));
    return Number.isSafeInteger(value) && value > 0 ? value : null;
  }
}
