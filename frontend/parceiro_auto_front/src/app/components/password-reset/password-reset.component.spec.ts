import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';

import { environment } from '../../../environments/environment';
import { ToastService } from '../../shared/toast/toast.service';
import { PasswordResetComponent } from './password-reset.component';

describe('Criar senha nova', () => {
  const base = `${environment.apiUrl}/users`;
  let http: HttpTestingController;
  let navigate: ReturnType<typeof vi.spyOn>;

  function create(email: string | null = 'Ana@Empresa.com.br') {
    TestBed.configureTestingModule({
      imports: [PasswordResetComponent],
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(email ? { email } : {}) } } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(PasswordResetComponent);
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

  it('traz o e-mail do login, manda o código e salva a senha nova entrando direto', () => {
    const fixture = create();
    const page = fixture.componentInstance;
    const toast = vi.spyOn(TestBed.inject(ToastService), 'show');

    page.sendCode();
    const request = http.expectOne(base + '/password-reset');
    expect(request.request.body).toEqual({ login: 'ana@empresa.com.br' });
    request.flush({ mensagem: 'ok', dados: null }, { status: 202, statusText: 'Accepted' });
    fixture.detectChanges();
    expect(page.codeSent()).toBe(true);
    expect(page.canResend()).toBe(false);

    page.onCodeInput('12 34 56');
    page.password.set('fraca');
    expect(page.ready()).toBe(false);
    page.password.set('Nova@1234');
    expect(page.ready()).toBe(true);
    expect(page.ruleMet((value) => value.length >= 8)).toBe(true);

    page.save();
    const confirm = http.expectOne(base + '/password-reset/confirm');
    expect(confirm.request.body).toEqual({ login: 'ana@empresa.com.br', code: '123456', newPassword: 'Nova@1234' });
    confirm.flush({ mensagem: 'ok', dados: { token: 'novo', user: { id: 1, login: 'ana@empresa.com.br', name: 'Ana' } } });

    expect(localStorage.getItem('parceiro-auto:token')).toBe('novo');
    expect(toast).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/dashboard']);
  });

  it('e-mail inválido não chama o servidor e código errado limpa o campo', () => {
    const fixture = create(null);
    const page = fixture.componentInstance;
    page.email.set('ana@');
    page.sendCode();
    expect(page.error()).toContain('e-mail válido');

    page.email.set('ana@empresa.com.br');
    page.sendCode();
    http.expectOne(base + '/password-reset').flush({ mensagem: 'ok', dados: null });
    page.onCodeInput('000000');
    page.password.set('Nova@1234');
    page.save();
    http.expectOne(base + '/password-reset/confirm').flush(
      { mensagem: 'Código inválido ou vencido.', dados: null }, { status: 400, statusText: 'Bad Request' });

    expect(page.code()).toBe('');
    expect(page.error()).toBe('Código inválido ou vencido.');

    page.useAnotherEmail();
    expect(page.codeSent()).toBe(false);
    expect(page.error()).toBeNull();
  });

  it('reenviar só depois de 60 segundos e falha no envio mostra a mensagem', () => {
    const fixture = create();
    const page = fixture.componentInstance;
    page.sendCode();
    http.expectOne(base + '/password-reset').flush({ mensagem: 'ok', dados: null });

    page.sendCode();
    http.expectNone(base + '/password-reset');

    vi.advanceTimersByTime(60_000);
    page.sendCode();
    http.expectOne(base + '/password-reset').flush({ mensagem: 'x' }, { status: 429, statusText: 'Too Many' });
    expect(page.error()).toContain('Muitas tentativas');
  });
});
