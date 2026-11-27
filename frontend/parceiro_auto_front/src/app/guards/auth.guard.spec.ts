import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { Observable, firstValueFrom } from 'rxjs';
import { authGuard } from './auth.guard';
import { environment } from '../../environments/environment';

describe('authGuard', () => {
  const TOKEN_KEY = 'parceiro-auto:token';
  const me = `${environment.apiUrl}/users/me`;
  let http: HttpTestingController;
  let router: Router;

  function runGuard(): Promise<boolean | UrlTree> {
    const result = TestBed.runInInjectionContext(() =>
      authGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)) as Observable<boolean | UrlTree>;
    return firstValueFrom(result);
  }

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
  });
  afterEach(() => { http.verify(); localStorage.clear(); });

  it('sem token bloqueia e manda para /login sem chamar o servidor', async () => {
    const result = await runGuard();
    http.expectNone(me);
    expect(router.serializeUrl(result as UrlTree)).toBe('/login');
  });

  it('com token, apos F5, busca /me e libera', async () => {
    localStorage.setItem(TOKEN_KEY, 'token-falso');
    const result = runGuard();
    http.expectOne(me).flush({ mensagem: 'ok', dados: { id: 1, login: 'a@a.com', name: 'A' } });
    expect(await result).toBe(true);
  });

  it('token invalido manda para /login com sessao expirada', async () => {
    localStorage.setItem(TOKEN_KEY, 'token-falso');
    const result = runGuard();
    http.expectOne(me).flush({ mensagem: 'Token invalido', dados: null }, { status: 401, statusText: 'Unauthorized' });
    expect(router.serializeUrl(await result as UrlTree)).toBe('/login?motivo=expirada');
    expect(localStorage.getItem(TOKEN_KEY)).toBeNull();
  });

  it('servidor fora do ar no F5 nao apaga o token nem diz sessao expirada', async () => {
    localStorage.setItem(TOKEN_KEY, 'token-falso');
    const result = runGuard();
    http.expectOne(me).error(new ProgressEvent('error'), { status: 0, statusText: '' });
    expect(router.serializeUrl(await result as UrlTree)).toBe('/login');
    expect(localStorage.getItem(TOKEN_KEY)).toBe('token-falso');
  });
});
