import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { CompanyService } from '../company.service';
import { Members, MembersService, roleLabel } from '../members.service';
import { CompanyMembers } from './company-members';

describe('Pessoas da empresa', () => {
  const owner: Members = {
    myRole: 'OWNER',
    members: [
      { userId: 1, name: 'Ana', email: 'ana@empresa.com.br', role: 'OWNER', you: true },
      { userId: 2, name: null, email: 'contador@escritorio.com.br', role: 'MANAGER', you: false },
    ],
    invites: [{ id: 9, email: 'novo@empresa.com.br', role: 'VIEWER', createdAt: '2026-12-17T12:00:00Z' }],
  };
  let service: Record<string, ReturnType<typeof vi.fn>>;
  let notifyChanged: ReturnType<typeof vi.fn>;

  function create(data: Members = owner) {
    service = {
      list: vi.fn(() => of(data)),
      invite: vi.fn(() => of({ id: 10, email: 'outro@empresa.com.br', role: 'MANAGER', createdAt: '' })),
      cancelInvite: vi.fn(() => of(undefined)),
      changeRole: vi.fn(() => of(undefined)),
      remove: vi.fn(() => of(undefined)),
      recoverAccess: vi.fn(() => of(undefined)),
    };
    notifyChanged = vi.fn();
    TestBed.configureTestingModule({
      imports: [CompanyMembers],
      providers: [
        provideRouter([]),
        { provide: MembersService, useValue: service },
        { provide: CompanyService, useValue: { findById: () => of({ tradeName: 'Padaria Sol' }), notifyChanged } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '5' }) } } },
      ],
    });
    const fixture = TestBed.createComponent(CompanyMembers);
    fixture.detectChanges();
    return fixture;
  }

  it('o dono vê papéis editáveis, convites pendentes e convida por e-mail', () => {
    const fixture = create();
    const page = fixture.componentInstance;
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Pessoas de Padaria Sol');
    expect(text).toContain('novo@empresa.com.br');
    expect(page.displayName(owner.members[1])).toBe('contador@escritorio.com.br');

    page.inviteEmail.set('ana@');
    page.invite();
    expect(page.error()).toContain('e-mail válido');
    page.inviteEmail.set('outro@empresa.com.br');
    page.invite();
    expect(service['invite']).toHaveBeenCalledWith(5, 'outro@empresa.com.br', 'MANAGER');
    expect(page.data()?.invites).toHaveLength(2);

    page.cancelInvite(9);
    expect(page.data()?.invites.map(invite => invite.id)).toEqual([10]);

    page.changeRole(owner.members[1], 'VIEWER');
    expect(service['changeRole']).toHaveBeenCalledWith(5, 2, 'VIEWER');
  });

  it('remover alguém recarrega; sair sozinho volta para a lista de empresas', () => {
    const fixture = create();
    const page = fixture.componentInstance;
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    page.removing.set(owner.members[1]);
    page.confirmRemove();
    expect(service['remove']).toHaveBeenCalledWith(5, 2);
    expect(service['list']).toHaveBeenCalledTimes(2);

    page.removing.set(owner.members[0]);
    page.confirmRemove();
    expect(notifyChanged).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/companies']);

    page.confirmRemove();
    expect(service['remove']).toHaveBeenCalledTimes(2);
  });

  it('recuperar acesso pede um e-mail válido e mostra o erro do servidor', () => {
    const fixture = create();
    const page = fixture.componentInstance;

    page.openRecover(owner.members[1]);
    page.recoverEmail.set('x');
    page.confirmRecover();
    expect(page.recoverError()).toContain('e-mail válido');

    service['recoverAccess'].mockReturnValueOnce(throwError(() => new Error('Esta pessoa também participa de empresas que não são suas.')));
    page.recoverEmail.set('nova@empresa.com.br');
    page.confirmRecover();
    expect(page.recoverError()).toContain('não são suas');

    page.confirmRecover();
    expect(page.recovering()).toBeNull();
  });

  it('quem só vê não tem ações de dono e erros aparecem na tela', () => {
    const fixture = create({ ...owner, myRole: 'VIEWER', invites: [] });
    const page = fixture.componentInstance;
    expect(page.isOwner()).toBe(false);
    expect((fixture.nativeElement as HTMLElement).querySelector('select')).toBeNull();
    expect(roleLabel('INVESTMENT_MANAGER')).toBe('Edita');
    expect(roleLabel('OUTRO')).toBe('OUTRO');

    service['changeRole'].mockReturnValueOnce(throwError(() => new Error('Só o dono da empresa pode fazer isso.')));
    page.changeRole(owner.members[1], 'OWNER');
    expect(page.error()).toBe('Só o dono da empresa pode fazer isso.');

    service['list'].mockReturnValueOnce(throwError(() => new Error('Empresa nao encontrada')));
    page.load();
    expect(page.error()).toBe('Empresa nao encontrada');
  });
});
