import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../environments/environment';
import { AccountService } from './account.service';
import { AuthService } from './auth.service';

describe('AccountService', () => {
  const base = `${environment.apiUrl}/users`;
  let http: HttpTestingController;
  let service: AccountService;
  let auth: AuthService;
  const session = { mensagem: 'ok', dados: { token: 'novo', user: { id: 1, login: 'ana@empresa.com.br', name: 'Ana' } } };

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    service = TestBed.inject(AccountService);
    auth = TestBed.inject(AuthService);
  });
  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it('troca de senha, sair de todos e e-mail novo guardam o token novo', () => {
    service.changePassword('Atual@123', 'Nova@1234').subscribe();
    const change = http.expectOne(base + '/me/password');
    expect(change.request.body).toEqual({ currentPassword: 'Atual@123', newPassword: 'Nova@1234' });
    change.flush(session);
    expect(localStorage.getItem('parceiro-auto:token')).toBe('novo');

    service.logoutEverywhere().subscribe();
    http.expectOne(base + '/me/logout-all').flush({ ...session, dados: { ...session.dados, token: 'outro' } });
    expect(auth.getToken()).toBe('outro');

    service.requestEmailChange('Atual@123', ' Nova@Empresa.com.br ').subscribe();
    expect(http.expectOne(base + '/me/email').request.body).toEqual({ currentPassword: 'Atual@123', newEmail: 'nova@empresa.com.br' });

    service.confirmEmailChange(' 123456 ').subscribe();
    const confirm = http.expectOne(base + '/me/email/confirm');
    expect(confirm.request.body).toEqual({ code: '123456' });
    confirm.flush(session);
  });

  it('nome novo atualiza o usuário do cabeçalho e excluir a conta encerra a sessão', () => {
    service.rename(' Ana Paula ').subscribe();
    const rename = http.expectOne(base + '/me');
    expect(rename.request.body).toEqual({ name: 'Ana Paula' });
    rename.flush({ mensagem: 'ok', dados: { id: 1, name: 'Ana Paula', login: 'ana@empresa.com.br', passwordChangedAt: null, lastLoginAt: null } });
    expect(auth.getCurrentUser()?.name).toBe('Ana Paula');

    localStorage.setItem('parceiro-auto:token', 't');
    service.deleteAccount('Atual@123').subscribe();
    http.expectOne(base + '/me/delete').flush(null, { status: 204, statusText: 'No Content' });
    expect(auth.getToken()).toBeNull();
  });

  it('convites recebidos: lista, aceita e recusa; erro vira mensagem', () => {
    let error = '';
    service.invites().subscribe();
    http.expectOne(base + '/me/invites').flush({ mensagem: 'ok', dados: [] });
    service.acceptInvite(3).subscribe();
    http.expectOne(base + '/me/invites/3/accept').flush({ mensagem: 'ok', dados: null });
    service.declineInvite(4).subscribe({ error: (err: Error) => (error = err.message) });
    http.expectOne(base + '/me/invites/4').flush({ mensagem: 'Convite nao encontrado', dados: null }, { status: 404, statusText: 'Not Found' });
    expect(error).toBe('Convite nao encontrado');
  });
});
