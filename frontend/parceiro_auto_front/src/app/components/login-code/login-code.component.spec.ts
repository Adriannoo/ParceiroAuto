import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';

import { environment } from '../../../environments/environment';
import { LoginCodeComponent } from './login-code.component';

describe('Entrar com código', () => {
  const base = `${environment.apiUrl}/users`;
  let http: HttpTestingController;
  let navigate: ReturnType<typeof vi.spyOn>;

  function create(email: string | null = 'ana@empresa.com.br') {
    TestBed.configureTestingModule({
      imports: [LoginCodeComponent],
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(email ? { email } : {}) } } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(LoginCodeComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    vi.useFakeTimers();
    localStorage.clear();
  });
  afterEach(() => {
    http.verify();
    vi.useRealTimers();
    localStorage.clear();
  });

  it('manda o código e entra sozinho com os 6 números', () => {
    const fixture = create();
    const page = fixture.componentInstance;

    page.sendCode();
    http.expectOne(base + '/login-code').flush({ mensagem: 'ok', dados: null });
    fixture.detectChanges();
    vi.runOnlyPendingTimers();

    page.onCodeInput('65-43-21');
    const request = http.expectOne(base + '/login-code/confirm');
    expect(request.request.body).toEqual({ login: 'ana@empresa.com.br', code: '654321' });
    request.flush({ mensagem: 'ok', dados: { token: 't', user: { id: 1, login: 'ana@empresa.com.br', name: 'Ana' } } });

    expect(navigate).toHaveBeenCalledWith(['/dashboard']);
  });

  it('código errado limpa o campo; e-mail inválido e envio com erro mostram a mensagem', () => {
    const fixture = create(null);
    const page = fixture.componentInstance;
    page.sendCode();
    expect(page.error()).toContain('e-mail válido');

    page.email.set('ana@empresa.com.br');
    page.sendCode();
    http.expectOne(base + '/login-code').flush({ mensagem: 'x' }, { status: 0, statusText: '' });
    expect(page.error()).toContain('Servidor fora do ar');

    page.sendCode();
    http.expectOne(base + '/login-code').flush({ mensagem: 'ok', dados: null });
    fixture.detectChanges();
    page.onCodeInput('111111');
    http.expectOne(base + '/login-code/confirm').flush(
      { mensagem: 'Código inválido ou vencido.', dados: null }, { status: 400, statusText: 'Bad Request' });
    vi.runOnlyPendingTimers();
    expect(page.code()).toBe('');
    expect(page.error()).toBe('Código inválido ou vencido.');

    page.confirm();
    http.expectNone(base + '/login-code/confirm');
    page.useAnotherEmail();
    expect(page.codeSent()).toBe(false);
  });
});
