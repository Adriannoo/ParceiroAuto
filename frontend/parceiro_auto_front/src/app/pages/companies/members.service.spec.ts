import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { MembersService } from './members.service';

describe('MembersService', () => {
  const base = `${environment.apiUrl}/companies`;
  let http: HttpTestingController;
  let service: MembersService;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    service = TestBed.inject(MembersService);
  });
  afterEach(() => http.verify());

  it('usa as rotas de papéis, membros, convites e recuperação', () => {
    let roles = new Map<number, string>();
    service.myRoles().subscribe(result => (roles = result));
    http.expectOne(base + '/roles').flush({ mensagem: 'ok', dados: [{ companyId: 5, role: 'VIEWER' }] });
    expect(roles.get(5)).toBe('VIEWER');

    service.list(5).subscribe();
    http.expectOne(base + '/5/members').flush({ mensagem: 'ok', dados: { myRole: 'OWNER', members: [], invites: [] } });
    service.invite(5, ' a@b.com ', 'VIEWER').subscribe();
    expect(http.expectOne(base + '/5/invites').request.body).toEqual({ email: 'a@b.com', role: 'VIEWER' });
    service.cancelInvite(5, 9).subscribe();
    expect(http.expectOne(base + '/5/invites/9').request.method).toBe('DELETE');
    service.changeRole(5, 2, 'OWNER').subscribe();
    expect(http.expectOne(base + '/5/members/2').request.method).toBe('PATCH');
    service.remove(5, 2).subscribe();
    expect(http.expectOne(base + '/5/members/2').request.method).toBe('DELETE');
    service.recoverAccess(5, 2, ' novo@b.com ').subscribe();
    expect(http.expectOne(base + '/5/members/2/recover-access').request.body).toEqual({ newEmail: 'novo@b.com' });
  });
});
