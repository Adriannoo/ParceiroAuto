import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, Subject } from 'rxjs';
import { vi } from 'vitest';
import { Company } from '../company.model';
import { CompanyService } from '../company.service';
import { CompanyList } from './company-list';
import { MembersService } from '../members.service';

import { ToastService } from '../../../shared/toast/toast.service';

describe('Exclusao de empresas', () => {
  const company = { id: 1, legalName: 'Empresa teste', tradeName: 'Teste', cnpj: '11222333000181' } as Company;
  let deletion: Subject<void>;
  let roles = of(new Map<number, string>());
  let service: { list: ReturnType<typeof vi.fn>; delete: ReturnType<typeof vi.fn> };

  beforeEach(async () => {
    vi.clearAllMocks();
    deletion = new Subject<void>();
    service = { list: vi.fn(() => of([company])), delete: vi.fn(() => deletion) };
    await TestBed.configureTestingModule({
      imports: [CompanyList],
      providers: [provideRouter([]), { provide: CompanyService, useValue: service },
        { provide: MembersService, useValue: { myRoles: () => roles } }],
    }).compileComponents();
  });

  it('mantem o modal e permite cancelar sem excluir', () => {
    const fixture = TestBed.createComponent(CompanyList);
    fixture.componentInstance.openConfirmation(company);
    fixture.detectChanges();
    const dialog = fixture.nativeElement.querySelector('dialog') as HTMLDialogElement;
    expect(dialog).toBeTruthy();
    expect(dialog.getAttribute('aria-labelledby')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('.btn-close').getAttribute('aria-label')).toBe('Fechar');
    // Esc pede para fechar; quem fecha é o @if da lista.
    dialog.dispatchEvent(new Event('cancel', { cancelable: true }));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('dialog')).toBeNull();
    expect(service.delete).not.toHaveBeenCalled();
    expect(TestBed.inject(ToastService).current()).toBeNull();
  });

  it('evita exclusao duplicada e atualiza a lista no sucesso', async () => {
    const fixture = TestBed.createComponent(CompanyList);
    const component = fixture.componentInstance;
    component.openConfirmation(company);
    component.confirmDeletion();
    component.confirmDeletion();
    expect(service.delete).toHaveBeenCalledTimes(1);
    component.closeConfirmation();
    expect(component.companyToDelete()).toBe(company);
    deletion.next();
    deletion.complete();
    expect(component.companyToDelete()).toBeNull();
    expect(component.deleting()).toBe(false);
    expect(service.list).toHaveBeenCalled();
    expect(TestBed.inject(ToastService).current()).toEqual(expect.objectContaining({ tone: 'info', text: 'Empresa excluída: Teste.' }));
  });

  it('mantem o modal e permite nova tentativa quando a API recusa', async () => {
    const component = TestBed.createComponent(CompanyList).componentInstance;
    component.openConfirmation(company);
    component.confirmDeletion();
    deletion.error({ status: 409, error: { mensagem: 'Esta empresa tem contas bancárias ou lançamentos.' } });
    expect(component.companyToDelete()).toBe(company);
    expect(component.deleting()).toBe(false);
    expect(TestBed.inject(ToastService).current()).toEqual(
      expect.objectContaining({ tone: 'error', text: 'Esta empresa tem contas bancárias ou lançamentos.' }),
    );
    deletion = new Subject<void>();
    component.confirmDeletion();
    expect(service.delete).toHaveBeenCalledTimes(2);
    deletion.complete();
  });

  it('quem não é dono vê o papel no lugar de Editar e Excluir', () => {
    roles = of(new Map([[1, 'VIEWER']]));
    const fixture = TestBed.createComponent(CompanyList);
    fixture.detectChanges();
    const row = fixture.nativeElement.querySelector('tbody tr') as HTMLElement;

    expect(row.textContent).toContain('Pessoas');
    expect(row.textContent).toContain('Só vê');
    expect(row.textContent).not.toContain('Excluir');
    roles = of(new Map());
  });
});
