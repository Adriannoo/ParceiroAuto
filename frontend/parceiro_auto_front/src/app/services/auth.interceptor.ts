import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { ToastService } from '../shared/toast/toast.service';
import { environment } from '../../environments/environment';
import { AuthService } from './auth.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const toast = inject(ToastService);
  const isApi = request.url.startsWith(environment.apiUrl);
  const token = auth.getToken();

  // Coloca o token só nas chamadas da nossa API (nunca pra sites externos)
  const authRequest = isApi && token
    ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : request;

  return next(authRequest).pipe(
    catchError((error: HttpErrorResponse) => {
      const isLoginOrRegister = request.method === 'POST'
        && (request.url === `${environment.apiUrl}/users/login` || request.url === `${environment.apiUrl}/users`);

      if (isApi && error.status === 401 && !isLoginOrRegister) {
        auth.clearSession();
        router.navigate(['/login'], { queryParams: { motivo: 'expirada' } });
      }

      // Login com o e-mail ainda não confirmado também é 403, mas a tela leva para o código: sem aviso de permissão.
      const isEmailPending = error.error?.dados === 'EMAIL_NAO_CONFIRMADO';
      if (isApi && error.status === 403 && !isEmailPending) {
        toast.show(`Sem permissão. ${error.error?.mensagem || 'Você não tem acesso a este recurso.'}`, 'error');
      }

      if (isApi && error.status === 0 && !isLoginOrRegister) {
        toast.show('Servidor fora do ar. Tente de novo em instantes.', 'error');
      }

      return throwError(() => error);
    }),
  );
};