import { Injectable, inject, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, catchError, map, of, tap, throwError } from 'rxjs';
import { AuthResponse, User, UserRegistration, VerificationPending } from '../models/user.model';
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

/** Senha certa, mas o e-mail ainda não foi confirmado: a tela do código deve abrir. */
export class EmailNotConfirmedError extends Error {
  constructor(readonly email: string, message: string) {
    super(message);
  }
}

/** Converte um erro HTTP numa mensagem para mostrar na tela. */
export function apiErrorMessage(error: HttpErrorResponse): string {
  if (error.status === 0) return 'Servidor fora do ar. Tente novamente em instantes.';
  if (error.status === 429) return 'Muitas tentativas. Aguarde um minuto e tente novamente.';
  const validation = error.status === 400 && error.error?.dados;
  if (validation) return Object.values(validation).join(' ');
  return error.error?.mensagem || 'Não foi possível acessar o servidor. Tente novamente.';
}

// E-mail não diferencia maiúsculas: a API grava e busca o login sempre em minúsculas.
export function normalizeEmail(email: string): string {
  return email.trim().toLowerCase();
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
    return this.authenticate('/login', { login: normalizeEmail(email), password });
  }

  /** Cria a conta; ela só entra depois de confirmar o código enviado por e-mail. */
  register(data: UserRegistration): Observable<VerificationPending> {
    const body = { login: normalizeEmail(data.email), password: data.password, name: data.name.trim() };
    return this.http.post<ApiResponse<VerificationPending>>(this.apiUrl, body).pipe(
      map(response => response.dados),
      catchError(error => throwError(() => new Error(apiErrorMessage(error)))),
    );
  }

  /** Confirma o e-mail com o código; a resposta já traz o token, então entra direto. */
  confirmEmail(email: string, code: string): Observable<User> {
    return this.authenticate('/verify-email', { login: normalizeEmail(email), code: code.trim() });
  }

  /** Pede um código novo. O servidor responde igual exista a conta ou não. */
  resendCode(email: string): Observable<void> {
    return this.requestCode('/verify-email/resend', email);
  }

  /** Pede o código para criar uma senha nova. O servidor responde igual exista a conta ou não. */
  requestPasswordReset(email: string): Observable<void> {
    return this.requestCode('/password-reset', email);
  }

  /** Código + senha nova: salva, derruba os outros aparelhos e já entra. */
  resetPassword(email: string, code: string, newPassword: string): Observable<User> {
    return this.authenticate('/password-reset/confirm', { login: normalizeEmail(email), code: code.trim(), newPassword });
  }

  /** Pede o código para entrar sem a senha. */
  requestLoginCode(email: string): Observable<void> {
    return this.requestCode('/login-code', email);
  }

  loginWithCode(email: string, code: string): Observable<User> {
    return this.authenticate('/login-code/confirm', { login: normalizeEmail(email), code: code.trim() });
  }

  /** Troca de senha, "sair de todos" e troca de e-mail devolvem um token novo: o antigo deixou de valer. */
  storeSession(response: ApiResponse<AuthResponse>): User {
    const { token, user } = readAuthResponse(response);
    localStorage.setItem(TOKEN_KEY, token);
    this.user.set(user);
    return user;
  }

  /** O nome mudou em "Sua conta": o cabeçalho acompanha sem recarregar. */
  updateCurrentUser(user: User): void {
    this.user.set(user);
  }

  private requestCode(path: string, email: string): Observable<void> {
    return this.http.post<ApiResponse<null>>(this.apiUrl + path, { login: normalizeEmail(email) }).pipe(
      map(() => undefined),
      catchError(error => throwError(() => new Error(apiErrorMessage(error)))),
    );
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
        if (error instanceof HttpErrorResponse && error.status === 403 && error.error?.dados === 'EMAIL_NAO_CONFIRMADO') {
          const login = (body as { login: string }).login;
          return throwError(() => new EmailNotConfirmedError(login, apiErrorMessage(error)));
        }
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
