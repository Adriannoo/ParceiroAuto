import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from '../services/auth.service';

export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const hadToken = auth.isLoggedIn();

  return auth.checkSession().pipe(
    map(ok => {
      if (ok) return true;
      const expired = hadToken && !auth.isLoggedIn();   // tinha token e ele foi apagado = expirou
      return router.createUrlTree(['/login'], expired ? { queryParams: { motivo: 'expirada' } } : {});
    }),
  );
};