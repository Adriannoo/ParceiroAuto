import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthService, EmailNotConfirmedError } from './auth.service';
import { environment } from '../../environments/environment';

describe('Autenticacao com JWT', () => {
  let service: AuthService;
  let http: HttpTestingController;
  const base = `${environment.apiUrl}/users`;
  const user = { id: 1, login: 'aluno@example.com', name: 'Aluno' };
  const token = 'token-de-teste';
  const TOKEN_KEY = 'parceiro-auto:token';

  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('parceiro-auto:users:v1', 'senhas antigas');
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => { http.verify(); localStorage.clear(); });

  it('login salva o token e o usuario, sem cookie de sessao', () => {
    expect(localStorage.getItem('parceiro-auto:users:v1')).toBeNull();
    service.login(' Aluno@Example.com ', ' senha ').subscribe();
    const request = http.expectOne(base + '/login');
    expect(request.request.body).toEqual({ login: user.login, password: ' senha ' });
    expect(request.request.withCredentials).toBe(false);
    request.flush({ mensagem: 'ok', dados: { token, user } });
    expect(localStorage.getItem(TOKEN_KEY)).toBe(token);
    expect(service.getCurrentUser()).toEqual(user);
    expect(service.isLoggedIn()).toBe(true);
  });

  it('cadastro nao salva token: devolve o e-mail que espera o codigo; logout apaga sem chamar o servidor', () => {
    let pending: unknown;
    service.register({ email: user.login, name: 'Aluno', password: '123456' }).subscribe(value => pending = value);
    const request = http.expectOne(base);
    expect(request.request.body).toEqual({ login: user.login, name: 'Aluno', password: '123456' });
    request.flush({ mensagem: 'ok', dados: { login: user.login, codeValidMinutes: 10 } });
    expect(pending).toEqual({ login: user.login, codeValidMinutes: 10 });
    expect(localStorage.getItem(TOKEN_KEY)).toBeNull();

    service.confirmEmail(user.login, ' 123456 ').subscribe();
    const confirm = http.expectOne(base + '/verify-email');
    expect(confirm.request.body).toEqual({ login: user.login, code: '123456' });
    confirm.flush({ mensagem: 'ok', dados: { token, user } });
    expect(localStorage.getItem(TOKEN_KEY)).toBe(token);

    service.logout();
    http.expectNone(base + '/logout');
    expect(localStorage.getItem(TOKEN_KEY)).toBeNull();
    expect(service.getCurrentUser()).toBeNull();
  });

  it('login com e-mail pendente vira EmailNotConfirmedError com o e-mail', () => {
    let failure: unknown;
    service.login(' aluno@example.com ', 'Senha@123').subscribe({ error: error => failure = error });
    http.expectOne(base + '/login').flush(
      { mensagem: 'Confirme seu e-mail para entrar.', dados: 'EMAIL_NAO_CONFIRMADO' },
      { status: 403, statusText: 'Forbidden' },
    );
    expect(failure).toBeInstanceOf(EmailNotConfirmedError);
    expect((failure as EmailNotConfirmedError).email).toBe(user.login);
    expect(service.isLoggedIn()).toBe(false);
  });

  it('rejeita resposta de login sem token', () => {
    let message = '';
    service.login(user.login, '123456').subscribe({ error: error => message = error.message });
    http.expectOne(base + '/login').flush({ mensagem: 'ok', dados: user });
    expect(message).toContain('token');
    expect(service.isLoggedIn()).toBe(false);
  });

  it('sem token nao chama /me; com token busca o usuario (F5) e depois usa o que esta em memoria', () => {
    let result: boolean | undefined;
    service.checkSession().subscribe(value => result = value);
    http.expectNone(base + '/me');
    expect(result).toBe(false);

    localStorage.setItem(TOKEN_KEY, token);
    service.checkSession().subscribe(value => result = value);
    http.expectOne(base + '/me').flush({ mensagem: 'ok', dados: user });
    expect(result).toBe(true);
    expect(service.getCurrentUser()).toEqual(user);

    service.checkSession().subscribe(value => result = value);
    http.expectNone(base + '/me');
    expect(result).toBe(true);
  });

  it('token invalido no /me limpa a sessao', () => {
    localStorage.setItem(TOKEN_KEY, token);
    let result: boolean | undefined;
    service.checkSession().subscribe(value => result = value);
    http.expectOne(base + '/me').flush({ mensagem: 'Token invalido', dados: null }, { status: 401, statusText: 'Unauthorized' });
    expect(result).toBe(false);
    expect(localStorage.getItem(TOKEN_KEY)).toBeNull();
  });

  it('mostra a mensagem de senha invalida devolvida pelo servidor', () => {
    let message = '';
    service.login(user.login, 'errada').subscribe({ error: error => message = error.message });
    http.expectOne(base + '/login').flush({ mensagem: 'Login ou senha invalidos!', dados: null }, { status: 401, statusText: 'Unauthorized' });
    expect(message).toBe('Login ou senha invalidos!');
    expect(service.getCurrentUser()).toBeNull();
  });

  it('avisa quando o servidor esta fora do ar', () => {
    let message = '';
    service.login(user.login, '123456').subscribe({ error: error => message = error.message });
    http.expectOne(base + '/login').error(new ProgressEvent('error'), { status: 0, statusText: '' });
    expect(message).toBe('Servidor fora do ar. Tente novamente em instantes.');
  });

  it('avisa quando o login foi bloqueado por excesso de tentativas (429)', () => {
    let message = '';
    service.login(user.login, '123456').subscribe({ error: error => message = error.message });
    http.expectOne(base + '/login').flush('<html>429</html>', { status: 429, statusText: 'Too Many Requests' });
    expect(message).toBe('Muitas tentativas. Aguarde um minuto e tente novamente.');
  });
});
