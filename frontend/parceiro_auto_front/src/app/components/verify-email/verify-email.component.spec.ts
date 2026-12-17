import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';

import { environment } from '../../../environments/environment';
import { RESEND_SECONDS, VerifyEmailComponent } from './verify-email.component';

describe('Confirmar e-mail', () => {
  const base = `${environment.apiUrl}/users`;
  let http: HttpTestingController;
  let navigate: ReturnType<typeof vi.spyOn>;

  function create(email: string | null = 'ana@empresa.com.br') {
    TestBed.configureTestingModule({
      imports: [VerifyEmailComponent],
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(email ? { email } : {}) } } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(VerifyEmailComponent);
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

  it('mostra o e-mail e confere sozinho quando os 6 números são digitados', () => {
    const fixture = create();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('.subtitle')?.textContent).toContain('ana@empresa.com.br');

    fixture.componentInstance.onCodeInput('12a 34-56');
    const request = http.expectOne(base + '/verify-email');
    expect(request.request.body).toEqual({ login: 'ana@empresa.com.br', code: '123456' });
    request.flush({ mensagem: 'ok', dados: { token: 't', user: { id: 1, login: 'ana@empresa.com.br', name: 'Ana' } } });

    expect(navigate).toHaveBeenCalledWith(['/dashboard']);
    expect(localStorage.getItem('parceiro-auto:token')).toBe('t');
  });

  it('código errado limpa o campo e mostra a mensagem do servidor', () => {
    const fixture = create();
    fixture.componentInstance.onCodeInput('000000');
    http.expectOne(base + '/verify-email').flush(
      { mensagem: 'Código inválido ou vencido.', dados: null }, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();

    expect(fixture.componentInstance.code()).toBe('');
    expect((fixture.nativeElement as HTMLElement).querySelector('[role=alert]')?.textContent).toContain('Código inválido ou vencido.');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('só libera o reenvio depois de 60 segundos e reinicia a contagem', () => {
    const fixture = create();
    const component = fixture.componentInstance;
    expect(component.canResend()).toBe(false);
    expect(component.countdown()).toBe('1:00');

    vi.advanceTimersByTime((RESEND_SECONDS - 1) * 1000);
    component.resend();
    http.expectNone(base + '/verify-email/resend');

    vi.advanceTimersByTime(1000);
    expect(component.canResend()).toBe(true);
    component.resend();
    http.expectOne(base + '/verify-email/resend').flush({ mensagem: 'ok', dados: null }, { status: 202, statusText: 'Accepted' });
    expect(component.canResend()).toBe(false);
    expect(component.notice()).toContain('Código novo enviado');
  });

  it('sem e-mail na URL volta para o cadastro', () => {
    create(null);
    expect(navigate).toHaveBeenCalledWith(['/register']);
  });
});
