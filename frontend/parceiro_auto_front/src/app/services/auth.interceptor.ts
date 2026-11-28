import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { environment } from '../../environments/environment';
import { AuthService } from './auth.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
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

      if (isApi && error.status === 403) {
        void import('sweetalert2').then(({ default: Swal }) => Swal.fire({
          icon: 'warning',
          title: 'Sem permissão',
          text: error.error?.mensagem || 'Você não tem permissão para acessar este recurso.',
        }));
      }

      if (isApi && error.status === 0 && !isLoginOrRegister) {
        void import('sweetalert2').then(({ default: Swal }) => Swal.fire({
          icon: 'error',
          title: 'Servidor fora do ar',
          text: 'Não foi possível conectar ao servidor. Tente novamente em instantes.',
        }));
      }

      return throwError(() => error);
    }),
  );
};