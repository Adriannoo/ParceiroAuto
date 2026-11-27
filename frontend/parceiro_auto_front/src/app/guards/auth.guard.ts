import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from '../services/auth.service';

export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const hadToken = auth.isLoggedIn();

  return auth.checkSession().pipe(
    map(ok => ok
      ? true
      : router.createUrlTree(['/login'], hadToken ? { queryParams: { motivo: 'expirada' } } : {})),
  );
};