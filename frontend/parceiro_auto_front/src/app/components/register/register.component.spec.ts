import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { RegisterComponent } from './register.component';

describe('Cadastro', () => {
  let component: RegisterComponent;
  let fixture: ComponentFixture<RegisterComponent>;
  let element: HTMLElement;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
      imports: [RegisterComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(RegisterComponent);
    component = fixture.componentInstance;
    element = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
    await fixture.whenStable();
  });

  it('acende as regras da senha enquanto a pessoa digita', () => {
    component.form.controls['password'].setValue('Senha1');
    fixture.detectChanges();

    const met = [...element.querySelectorAll('.password-rules li.met')].map((li) => li.textContent?.trim());
    expect(met).toEqual([expect.stringContaining('Uma letra maiúscula'), expect.stringContaining('Um número')]);
    expect(component.form.controls['password'].hasError('weakPassword')).toBe(true);
  });

  it('oferece o domínio certo e troca com um clique', () => {
    component.form.controls['email'].setValue('ana@gmial.com');
    fixture.detectChanges();

    element.querySelector<HTMLButtonElement>('.email-suggestion button')!.click();
    fixture.detectChanges();

    expect(component.form.controls['email'].value).toBe('ana@gmail.com');
    expect(element.querySelector('.email-suggestion')).toBeNull();
  });

  it('não envia senha fraca nem e-mail sem domínio', () => {
    component.form.setValue({ name: 'Ana Souza', email: 'ana@empresa', password: 'senha123', confirmPassword: 'senha123' });
    component.submit();

    TestBed.inject(HttpTestingController).expectNone(`${environment.apiUrl}/users`);
    expect(component.form.invalid).toBe(true);
  });

  it('envia o e-mail em minúsculas quando tudo está certo', () => {
    component.form.setValue({ name: 'Ana Souza', email: 'Ana@Empresa.com.br', password: 'Senha@123', confirmPassword: 'Senha@123' });
    component.submit();

    const request = TestBed.inject(HttpTestingController).expectOne(`${environment.apiUrl}/users`);
    expect(request.request.body).toEqual(expect.objectContaining({ login: 'ana@empresa.com.br', password: 'Senha@123' }));
  });

  it('depois do cadastro abre a tela do código, sem entrar ainda', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    component.form.setValue({ name: 'Ana Souza', email: 'ana@empresa.com.br', password: 'Senha@123', confirmPassword: 'Senha@123' });
    component.submit();

    TestBed.inject(HttpTestingController).expectOne(`${environment.apiUrl}/users`)
      .flush({ mensagem: 'ok', dados: { login: 'ana@empresa.com.br', codeValidMinutes: 10 } });

    expect(navigate).toHaveBeenCalledWith(['/verify-email'], { queryParams: { email: 'ana@empresa.com.br' } });
    expect(localStorage.getItem('parceiro-auto:token')).toBeNull();
  });
});
