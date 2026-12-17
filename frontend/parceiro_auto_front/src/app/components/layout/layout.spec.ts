import { provideRouter, Router } from '@angular/router';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { EMPTY, of } from 'rxjs';
import { CompanyService } from '../../pages/companies/company.service';
import { AuthService } from '../../services/auth.service';
import { CurrentCompanyService } from '../../services/current-company.service';

import { Layout } from './layout';

describe('Layout', () => {
  let component: Layout;
  let fixture: ComponentFixture<Layout>;
  let logout: ReturnType<typeof vi.fn>;

  const element = () => fixture.nativeElement as HTMLElement;
  const prefsButton = () => element().querySelector('.prefs-btn') as HTMLButtonElement;
  const panel = () => element().querySelector('.prefs-panel');

  beforeEach(async () => {
    localStorage.clear();
    logout = vi.fn();
    await TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: CompanyService, useValue: { companiesChanged: EMPTY, list: () => of([]) } },
        { provide: AuthService, useValue: { getCurrentUser: () => ({ name: 'Dono da oficina' }), logout } },
      ],
      imports: [Layout],
    }).compileComponents();

    fixture = TestBed.createComponent(Layout);
    component = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
  });

  afterEach(() => localStorage.clear());

  it('sem empresa, Lançamentos, Contas e Relatórios aparecem travados', () => {
    const context = TestBed.inject(CurrentCompanyService);
    context.setCompanyCount(0);
    fixture.detectChanges();
    const locked = [...element().querySelectorAll('.nav .locked')].map((item) => item.textContent?.trim());
    expect(locked).toEqual(['Lançamentos', 'Contas', 'Relatórios']);
    expect(element().querySelector('.nav a[href="/transactions"]')).toBeNull();

    context.setCompanyCount(1);
    fixture.detectChanges();
    expect(element().querySelectorAll('.nav .locked').length).toBe(0);
    expect(element().querySelector('.nav a[href="/transactions"]')).not.toBeNull();
  });

  it('mostra a logo e o menu Ajustes fechado', () => {
    expect(element().querySelector('app-logo')).not.toBeNull();
    expect(prefsButton().getAttribute('aria-expanded')).toBe('false');
    expect(panel()).toBeNull();
  });

  it('abre o Ajustes, foca a opção marcada e troca o tema', async () => {
    prefsButton().click();
    fixture.detectChanges();
    await fixture.whenStable();

    expect(prefsButton().getAttribute('aria-expanded')).toBe('true');
    const checked = element().querySelector('input[name="theme"]:checked') as HTMLInputElement;
    expect(checked.value).toBe('dark');
    expect(document.activeElement).toBe(checked);

    const light = element().querySelector('input[name="theme"][value="light"]') as HTMLInputElement;
    light.click();
    fixture.detectChanges();

    expect(document.documentElement.dataset['theme']).toBe('light');
    expect(localStorage.getItem('theme')).toBe('light');
  });

  it('fecha com Esc e devolve o foco ao botão', () => {
    prefsButton().click();
    fixture.detectChanges();

    panel()!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    fixture.detectChanges();

    expect(panel()).toBeNull();
    expect(document.activeElement).toBe(prefsButton());
  });

  it('fecha com clique fora do menu', () => {
    prefsButton().click();
    fixture.detectChanges();

    document.body.click();
    fixture.detectChanges();

    expect(component.prefsOpen()).toBe(false);
    expect(panel()).toBeNull();
  });

  it('Sair encerra a sessão e volta para o login', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    prefsButton().click();
    fixture.detectChanges();

    const account = element().querySelector('.account a.link') as HTMLAnchorElement;
    expect(account.getAttribute('href')).toBe('/account');
    (element().querySelector('.account button.link') as HTMLButtonElement).click();

    expect(logout).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/login']);
    expect(component.prefsOpen()).toBe(false);
  });
});
