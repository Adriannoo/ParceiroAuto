import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, throwError } from 'rxjs';
import { ApiResponse } from '../models/api-response.model';
import { AuthResponse, User } from '../models/user.model';
import { environment } from '../../environments/environment';
import { AuthService, apiErrorMessage } from './auth.service';

export interface Account {
  id: number;
  name: string | null;
  login: string;
  passwordChangedAt: string | null;
  lastLoginAt: string | null;
}

export interface ReceivedInvite {
  id: number;
  companyId: number;
  companyName: string;
  role: string;
  invitedBy: string | null;
  createdAt: string;
}

/** Tela "Sua conta": dados, senha, sessões, e-mail, exclusão e convites recebidos. */
@Injectable({ providedIn: 'root' })
export class AccountService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly apiUrl = `${environment.apiUrl}/users`;

  account(): Observable<Account> {
    return this.http.get<ApiResponse<Account>>(`${this.apiUrl}/me/account`).pipe(map(r => r.dados), readError());
  }

  rename(name: string): Observable<Account> {
    return this.http.patch<ApiResponse<Account>>(`${this.apiUrl}/me`, { name: name.trim() }).pipe(
      map(r => r.dados),
      map(account => {
        this.auth.updateCurrentUser({ id: account.id, login: account.login, name: account.name });
        return account;
      }),
      readError(),
    );
  }

  /** Senha nova: o servidor derruba os outros aparelhos e devolve um token novo para este. */
  changePassword(currentPassword: string, newPassword: string): Observable<User> {
    return this.renewing(`${this.apiUrl}/me/password`, { currentPassword, newPassword });
  }

  logoutEverywhere(): Observable<User> {
    return this.renewing(`${this.apiUrl}/me/logout-all`, {});
  }

  requestEmailChange(currentPassword: string, newEmail: string): Observable<void> {
    return this.http.post<ApiResponse<null>>(`${this.apiUrl}/me/email`, { currentPassword, newEmail: newEmail.trim().toLowerCase() })
      .pipe(map(() => undefined), readError());
  }

  confirmEmailChange(code: string): Observable<User> {
    return this.renewing(`${this.apiUrl}/me/email/confirm`, { code: code.trim() });
  }

  deleteAccount(currentPassword: string): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/me/delete`, { currentPassword }).pipe(
      map(() => this.auth.clearSession()),
      readError(),
    );
  }

  invites(): Observable<ReceivedInvite[]> {
    return this.http.get<ApiResponse<ReceivedInvite[]>>(`${this.apiUrl}/me/invites`).pipe(map(r => r.dados), readError());
  }

  acceptInvite(id: number): Observable<void> {
    return this.http.post<ApiResponse<null>>(`${this.apiUrl}/me/invites/${id}/accept`, {}).pipe(map(() => undefined), readError());
  }

  declineInvite(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/me/invites/${id}`).pipe(map(() => undefined), readError());
  }

  private renewing(url: string, body: object): Observable<User> {
    return this.http.post<ApiResponse<AuthResponse>>(url, body).pipe(map(r => this.auth.storeSession(r)), readError());
  }
}

/** Troca o erro HTTP pela mensagem que a tela mostra. */
export function readError<T>() {
  return catchError<T, Observable<never>>((error: HttpErrorResponse) => throwError(() => new Error(apiErrorMessage(error))));
}
