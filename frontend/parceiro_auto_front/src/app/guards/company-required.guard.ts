import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';

import { CompanyService } from '../pages/companies/company.service';
import { CurrentCompanyService } from '../services/current-company.service';

/**
 * Lançamentos, contas e relatórios só fazem sentido com uma empresa.
 * Sem nenhuma, a pessoa volta para a visão geral, onde está a trilha do começo.
 */
export const companyRequiredGuard: CanActivateFn = () => {
  const context = inject(CurrentCompanyService);
  const router = inject(Router);
  const toStart = router.createUrlTree(['/dashboard']);
  const known = context.companyCount();

  if (known !== null) return known > 0 ? true : toStart;

  // Entrou direto pela URL: a lista ainda não chegou, então pergunta ao servidor.
  return inject(CompanyService).list().pipe(
    map((companies) => {
      const active = companies.filter((company) => company.active).length;
      context.setCompanyCount(active);
      return active > 0 ? true : toStart;
    }),
    catchError(() => of(true)),
  );
};
