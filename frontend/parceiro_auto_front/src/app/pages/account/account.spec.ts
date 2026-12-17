import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AccountService } from '../../services/account.service';
import { CompanyService } from '../companies/company.service';
import { AccountPage } from './account';

describe('Sua conta', () => {
  const account = { id: 1, name: 'Ana', login: 'ana@empresa.com.br', passwordChangedAt: null, lastLoginAt: '2026-12-17T12:00:00Z' };
  const invite = { id: 3, companyId: 5, companyName: 'Padaria Sol', role: 'MANAGER', invitedBy: 'Bia', createdAt: '' };
  const user = { id: 1, login: 'nova@empresa.com.br', name: 'Ana' };
  let service: Record<string, ReturnType<typeof vi.fn>>;

  function create() {
    service = {
      account: vi.fn(() => of(account)),
      invites: vi.fn(() => of([invite])),
      rename: vi.fn(() => of({ ...account, name: 'Ana Paula' })),
      requestEmailChange: vi.fn(() => of(undefined)),
      confirmEmailChange: vi.fn(() => of(user)),
      changePassword: vi.fn(() => of(user)),
      logoutEverywhere: vi.fn(() => of(user)),
      acceptInvite: vi.fn(() => of(undefined)),
      declineInvite: vi.fn(() => of(undefined)),
      deleteAccount: vi.fn(() => of(undefined)),
    };
    TestBed.configureTestingModule({
      imports: [AccountPage],
      providers: [
        provideRouter([]),
        { provide: AccountService, useValue: service },
        { provide: CompanyService, useValue: { notifyChanged: vi.fn() } },
      ],
    });
    const fixture = TestBed.createComponent(AccountPage);
    fixture.detectChanges();
    return fixture;
  }

  it('mostra convites e dados; aceita, recusa e salva o nome', () => {
    const fixture = create();
    const page = fixture.componentInstance;
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Padaria Sol');
    expect(text).toContain('convite de Bia');
    expect(text).toContain('A mesma do cadastro');

    expect(page.nameChanged()).toBe(false);
    page.name.set(' Ana Paula ');
    page.saveName();
    expect(service['rename']).toHaveBeenCalledWith(' Ana Paula ');
    expect(page.account()?.name).toBe('Ana Paula');

    page.accept(invite);
    expect(page.invites()).toEqual([]);
    page.invites.set([invite]);
    page.decline(invite);
    expect(page.invites()).toEqual([]);
  });

  it('troca o e-mail em dois passos e a senha com as regras', () => {
    const fixture = create();
    const page = fixture.componentInstance;

    page.edit('email');
    page.newEmail.set('nova@');
    page.requestEmailChange();
    expect(page.error()).toContain('e-mail válido');
    page.newEmail.set('nova@empresa.com.br');
    page.currentPassword.set('Atual@123');
    page.requestEmailChange();
    expect(page.editing()).toBe('email-code');
    page.onEmailCode('12 34 56');
    expect(service['confirmEmailChange']).toHaveBeenCalledWith('123456');
    expect(page.account()?.login).toBe('nova@empresa.com.br');

    page.edit('password');
    page.currentPassword.set('Atual@123');
    page.newPassword.set('fraca');
    expect(page.passwordReady()).toBe(false);
    expect(page.ruleMet((value) => value.length >= 8)).toBe(false);
    page.newPassword.set('Nova@1234');
    page.changePassword();
    expect(service['changePassword']).toHaveBeenCalledWith('Atual@123', 'Nova@1234');
    expect(page.editing()).toBe('none');

    page.logoutEverywhere();
    expect(service['logoutEverywhere']).toHaveBeenCalled();
  });

  it('código de e-mail errado limpa o campo; excluir conta pede a senha e mostra o bloqueio', () => {
    const fixture = create();
    const page = fixture.componentInstance;
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    service['confirmEmailChange'].mockReturnValueOnce(throwError(() => new Error('Código inválido ou vencido.')));
    page.onEmailCode('000000');
    expect(page.emailCode()).toBe('');
    expect(page.error()).toBe('Código inválido ou vencido.');

    page.openDelete();
    page.confirmDelete();
    expect(service['deleteAccount']).not.toHaveBeenCalled();
    service['deleteAccount'].mockReturnValueOnce(throwError(() => new Error('Você é o único dono de: Padaria Sol.')));
    page.deletePassword.set('Atual@123');
    page.confirmDelete();
    expect(page.deleteError()).toContain('único dono');

    page.confirmDelete();
    expect(navigate).toHaveBeenCalledWith(['/login']);
    expect(page.deleteOpen()).toBe(false);
  });

  it('falha ao carregar a conta mostra a mensagem', () => {
    TestBed.configureTestingModule({
      imports: [AccountPage],
      providers: [
        provideRouter([]),
        { provide: AccountService, useValue: { account: () => throwError(() => new Error('Servidor fora do ar.')), invites: () => throwError(() => new Error('x')) } },
        { provide: CompanyService, useValue: {} },
      ],
    });
    const fixture = TestBed.createComponent(AccountPage);
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('Servidor fora do ar.');
    expect(fixture.componentInstance.invites()).toEqual([]);
  });
});
