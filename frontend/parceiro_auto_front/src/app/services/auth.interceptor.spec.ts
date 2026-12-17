import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { ToastService } from '../shared/toast/toast.service';
import { authInterceptor } from './auth.interceptor';
import { environment } from '../../environments/environment';


describe('Interceptor JWT', () => {
  const TOKEN_KEY = 'parceiro-auto:token';
  const api = environment.apiUrl;
  let client: HttpClient;
  let http: HttpTestingController;
  let navigate: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [
      provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting(), provideRouter([]),
    ] });
    client = TestBed.inject(HttpClient);
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  });
  afterEach(() => { http.verify(); localStorage.clear(); });

  it('envia Authorization: Bearer so para a API, sem cookie', () => {
    localStorage.setItem(TOKEN_KEY, 'abc');
    client.get(`${api}/companies`).subscribe();
    const internal = http.expectOne(`${api}/companies`);
    expect(internal.request.headers.get('Authorization')).toBe('Bearer abc');
    expect(internal.request.withCredentials).toBe(false);
    internal.flush([]);

    client.get('https://example.com/data').subscribe();
    const external = http.expectOne('https://example.com/data');
    expect(external.request.headers.has('Authorization')).toBe(false);
    external.flush([]);
  });

  it('sem token nao envia Authorization', () => {
    client.get(`${api}/companies`).subscribe();
    const request = http.expectOne(`${api}/companies`);
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush([]);
  });

  it('401 limpa o token e manda para o login com sessao expirada', () => {
    localStorage.setItem(TOKEN_KEY, 'expirado');
    client.get(`${api}/companies`).subscribe({ error: () => undefined });
    http.expectOne(`${api}/companies`).flush({ mensagem: 'Token expirado', dados: null }, { status: 401, statusText: 'Unauthorized' });
    expect(localStorage.getItem(TOKEN_KEY)).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { motivo: 'expirada' } });
  });

  it('401 no proprio login nao redireciona (e senha errada)', () => {
    client.post(`${api}/users/login`, {}).subscribe({ error: () => undefined });
    http.expectOne(`${api}/users/login`).flush({ mensagem: 'Login ou senha invalidos!', dados: null }, { status: 401, statusText: 'Unauthorized' });
    expect(navigate).not.toHaveBeenCalled();
  });

  it('403 mostra aviso de sem permissao e mantem o usuario logado', async () => {
    localStorage.setItem(TOKEN_KEY, 'abc');
    client.get(`${api}/companies/9`).subscribe({ error: () => undefined });
    http.expectOne(`${api}/companies/9`).flush({ mensagem: 'Acesso negado', dados: null }, { status: 403, statusText: 'Forbidden' });
    expect(TestBed.inject(ToastService).current()).toEqual(expect.objectContaining({ tone: 'error', text: 'Sem permissão. Acesso negado' }));
    expect(localStorage.getItem(TOKEN_KEY)).toBe('abc');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('403 de e-mail nao confirmado no login nao mostra aviso de permissao', () => {
    client.post(`${api}/users/login`, {}).subscribe({ error: () => undefined });
    http.expectOne(`${api}/users/login`).flush({ mensagem: 'Confirme o e-mail', dados: 'EMAIL_NAO_CONFIRMADO' }, { status: 403, statusText: 'Forbidden' });
    expect(TestBed.inject(ToastService).current()).toBeNull();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('status 0 avisa servidor fora do ar e mantem o token', async () => {
    localStorage.setItem(TOKEN_KEY, 'abc');
    client.get(`${api}/companies`).subscribe({ error: () => undefined });
    http.expectOne(`${api}/companies`).error(new ProgressEvent('error'), { status: 0, statusText: '' });
    expect(TestBed.inject(ToastService).current()?.text).toContain('Servidor fora do ar');
    expect(localStorage.getItem(TOKEN_KEY)).toBe('abc');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('status 0 no login nao abre aviso (o banner do login ja mostra)', async () => {
    client.post(`${api}/users/login`, {}).subscribe({ error: () => undefined });
    http.expectOne(`${api}/users/login`).error(new ProgressEvent('error'), { status: 0, statusText: '' });
    await new Promise(resolve => setTimeout(resolve, 20));
    expect(TestBed.inject(ToastService).current()).toBeNull();
  });
});
