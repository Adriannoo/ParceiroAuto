import {
  Component,
  DestroyRef,
  ElementRef,
  HostListener,
  Injector,
  OnInit,
  afterNextRender,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, filter, of, startWith, switchMap } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Company } from '../../pages/companies/company.model';
import { CompanyService } from '../../pages/companies/company.service';
import { AuthService } from '../../services/auth.service';
import { CurrentCompanyService } from '../../services/current-company.service';
import { PrefsService, TextSize, ThemeChoice } from '../../services/prefs.service';
import { Logo } from '../../shared/logo/logo';

@Component({
  selector: 'app-layout',
  imports: [FormsModule, RouterOutlet, RouterLink, RouterLinkActive, Logo],
  templateUrl: './layout.html',
  styleUrl: './layout.scss',
})
export class Layout implements OnInit {
  private authService = inject(AuthService);
  private companyService = inject(CompanyService);
  private currentCompanyService = inject(CurrentCompanyService);
  private router = inject(Router);
  private destroyRef = inject(DestroyRef);
  private host: ElementRef<HTMLElement> = inject(ElementRef);
  private injector = inject(Injector);
  protected prefs = inject(PrefsService);

  user = computed(() => this.authService.getCurrentUser());
  companies = signal<Company[]>([]);
  currentCompanyId = this.currentCompanyService.currentCompanyId;
  /** Sem empresa, só a visão geral (com a trilha) e Empresas ficam abertas. */
  locked = computed(() => this.currentCompanyService.companyCount() === 0);
  prefsOpen = signal(false);
  /** Posição do sublinhado do menu, medida no link ativo. */
  indicator = signal({ transform: 'scaleX(0)', visible: false });

  readonly themes: { value: ThemeChoice; label: string }[] = [
    { value: 'dark', label: 'Escuro' },
    { value: 'light', label: 'Claro' },
    { value: 'system', label: 'Igual ao computador' },
  ];
  readonly sizes: { value: TextSize; label: string }[] = [
    { value: 'md', label: 'Normal' },
    { value: 'lg', label: 'Maior' },
  ];

  constructor() {
    afterNextRender(() => {
      this.moveIndicator();
      void document.fonts?.ready.then(() => this.moveIndicator());
    });
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      takeUntilDestroyed(),
    ).subscribe(() => afterNextRender(() => this.moveIndicator(), { injector: this.injector }));
  }

  @HostListener('window:resize')
  moveIndicator(): void {
    const link = this.host.nativeElement.querySelector<HTMLElement>('.nav a.active');
    if (!link) {
      this.indicator.update((current) => ({ ...current, visible: false }));
      return;
    }
    this.indicator.set({ transform: `translateX(${link.offsetLeft}px) scaleX(${link.offsetWidth / 100})`, visible: true });
  }

  ngOnInit(): void {
    this.companyService.companiesChanged.pipe(
      startWith(undefined),
      switchMap(() => this.companyService.list().pipe(catchError(() => of([])))),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((companies) => {
      const activeCompanies = companies.filter((company) => company.active);
      this.companies.set(activeCompanies);
      this.currentCompanyService.setCompanyCount(activeCompanies.length);
      this.currentCompanyService.ensureCompany(activeCompanies.map((company) => company.id));
    });
  }

  /** Fecha o menu Ajustes ao clicar fora dele. */
  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    const prefs = this.host.nativeElement.querySelector('.prefs');
    if (this.prefsOpen() && prefs && !prefs.contains(event.target as Node)) {
      this.prefsOpen.set(false);
    }
  }

  /** Abre ou fecha o menu Ajustes; ao abrir, o foco vai para a opção marcada. */
  togglePrefs(): void {
    const open = !this.prefsOpen();
    this.prefsOpen.set(open);
    if (!open) return;
    afterNextRender(
      () => this.host.nativeElement.querySelector<HTMLInputElement>('.prefs-panel input:checked')?.focus(),
      { injector: this.injector },
    );
  }

  closePrefs(button: HTMLButtonElement): void {
    if (!this.prefsOpen()) return;
    this.prefsOpen.set(false);
    button.focus();
  }

  setCurrentCompany(companyId: number | string): void {
    this.currentCompanyService.setCurrentCompanyId(Number(companyId));
  }

  logout(): void {
    this.prefsOpen.set(false);
    this.authService.logout();
    this.currentCompanyService.setCurrentCompanyId(null);
    this.router.navigate(['/login']);
  }
}
