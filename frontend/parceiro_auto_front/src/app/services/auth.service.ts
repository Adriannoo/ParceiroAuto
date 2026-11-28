import { Injectable, inject, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, catchError, map, of, tap, throwError } from 'rxjs';
import { AuthResponse, User, UserRegistration } from '../models/user.model';
import { ApiResponse } from '../models/api-response.model';
import { environment } from '../../environments/environment';

const TOKEN_KEY = 'parceiro-auto:token';

/** Único lugar que conhece o formato da resposta de login/cadastro.
 *  Se o colega mudar o JSON do back, só muda aqui. */
function readAuthResponse(response: ApiResponse<AuthResponse>): AuthResponse {
  const token = response?.dados?.token;
  const user = response?.dados?.user;
  if (!token || !user) {
    throw new Error('Resposta de login inválida: token não recebido.');
  }
  return { token, user };
}

/** Converte um erro HTTP numa mensagem para mostrar na tela. */
export function apiErrorMessage(error: HttpErrorResponse): string {
  if (error.status === 0) return 'Servidor fora do ar. Tente novamente em instantes.';
  if (error.status === 429) return 'Muitas tentativas. Aguarde um minuto e tente novamente.';
  const validation = error.status === 400 && error.error?.dados;
  if (validation) return Object.values(validation).join(' ');
  return error.error?.mensagem || 'Não foi possível acessar o servidor. Tente novamente.';
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiUrl}/users`;
  private readonly user = signal<User | null>(null);

  constructor() {
    localStorage.removeItem('parceiro-auto:users:v1');
    localStorage.removeItem('parceiro-auto:logado:v1');
  }

  login(email: string, password: string): Observable<User> {
    return this.authenticate('/login', { login: email.trim(), password });
  }

  register(data: UserRegistration): Observable<User> {
    return this.authenticate('', { login: data.email.trim(), password: data.password, name: data.name.trim() });
  }

  private authenticate(path: string, body: object): Observable<User> {
    return this.http.post<ApiResponse<AuthResponse>>(this.apiUrl + path, body).pipe(
      map(readAuthResponse),
      tap(({ token, user }) => {
        localStorage.setItem(TOKEN_KEY, token);
        this.user.set(user);
      }),
      map(({ user }) => user),
      catchError(error => {
        this.clearSession();
        const message = error instanceof HttpErrorResponse ? apiErrorMessage(error) : error.message;
        return throwError(() => new Error(message));
      }),
    );
  }

  getToken(): string | null {
    return localStorage.getItem(TOKEN_KEY);
  }

  isLoggedIn(): boolean {
    return this.getToken() !== null;
  }

  /** Usado pelo guard: sem token = false; com token e sem usuário em memória (F5) busca /me. */
  checkSession(): Observable<boolean> {
    if (!this.isLoggedIn()) return of(false);
    if (this.user()) return of(true);
    return this.http.get<ApiResponse<User>>(this.apiUrl + '/me').pipe(
      tap(response => this.user.set(response.dados)),
      map(() => true),
      catchError((error: HttpErrorResponse) => {
        if (error.status === 401) this.clearSession();   // só token inválido desloga
        return of(false);
      }),
    );
  }

  /** Logout só no front: o JWT não tem sessão no servidor pra encerrar. */
  logout(): void {
    this.clearSession();
  }

  clearSession(): void {
    localStorage.removeItem(TOKEN_KEY);
    this.user.set(null);
  }

  getCurrentUser(): User | null { return this.user(); }
}
