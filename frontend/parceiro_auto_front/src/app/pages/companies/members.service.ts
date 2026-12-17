import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { ApiResponse } from '../../models/api-response.model';
import { environment } from '../../../environments/environment';
import { readError } from '../../services/account.service';

export type CompanyRole = 'OWNER' | 'MANAGER' | 'INVESTMENT_MANAGER' | 'VIEWER';

/** Papéis oferecidos ao convidar ou mudar alguém, na ordem do mais amplo ao mais restrito. */
export const ROLE_OPTIONS: readonly { value: CompanyRole; label: string; hint: string }[] = [
  { value: 'OWNER', label: 'Dono', hint: 'Tudo, inclusive convidar pessoas e excluir a empresa.' },
  { value: 'MANAGER', label: 'Edita', hint: 'Lança, edita e vê relatórios. Não convida nem exclui.' },
  { value: 'VIEWER', label: 'Só vê', hint: 'Consulta e relatórios, sem alterar nada.' },
];

export function roleLabel(role: string): string {
  if (role === 'INVESTMENT_MANAGER') return 'Edita';
  return ROLE_OPTIONS.find(option => option.value === role)?.label ?? role;
}

export interface Member {
  userId: number;
  name: string | null;
  email: string;
  role: CompanyRole;
  you: boolean;
}

export interface PendingInvite {
  id: number;
  email: string;
  role: CompanyRole;
  createdAt: string;
}

export interface Members {
  myRole: CompanyRole;
  members: Member[];
  invites: PendingInvite[];
}

/** Quem participa de cada empresa: papéis, convites e recuperação de acesso pelo dono. */
@Injectable({ providedIn: 'root' })
export class MembersService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiUrl}/companies`;

  /** Papel de quem está logado em cada empresa (companyId → papel). */
  myRoles(): Observable<Map<number, CompanyRole>> {
    return this.http.get<ApiResponse<{ companyId: number; role: CompanyRole }[]>>(`${this.apiUrl}/roles`).pipe(
      map(r => new Map(r.dados.map(item => [item.companyId, item.role]))),
      readError(),
    );
  }

  list(companyId: number): Observable<Members> {
    return this.http.get<ApiResponse<Members>>(`${this.apiUrl}/${companyId}/members`).pipe(map(r => r.dados), readError());
  }

  invite(companyId: number, email: string, role: CompanyRole): Observable<PendingInvite> {
    return this.http.post<ApiResponse<PendingInvite>>(`${this.apiUrl}/${companyId}/invites`, { email: email.trim(), role })
      .pipe(map(r => r.dados), readError());
  }

  cancelInvite(companyId: number, inviteId: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${companyId}/invites/${inviteId}`).pipe(map(() => undefined), readError());
  }

  changeRole(companyId: number, userId: number, role: CompanyRole): Observable<void> {
    return this.http.patch<ApiResponse<null>>(`${this.apiUrl}/${companyId}/members/${userId}`, { role })
      .pipe(map(() => undefined), readError());
  }

  remove(companyId: number, userId: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${companyId}/members/${userId}`).pipe(map(() => undefined), readError());
  }

  recoverAccess(companyId: number, userId: number, newEmail: string): Observable<void> {
    return this.http.post<ApiResponse<null>>(`${this.apiUrl}/${companyId}/members/${userId}/recover-access`, { newEmail: newEmail.trim() })
      .pipe(map(() => undefined), readError());
  }
}
