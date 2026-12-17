import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';

import { CompanyService } from '../company.service';
import { CompanyForm } from './company-form';

describe('Buscar CNPJ', () => {
  it('dados da Receita entram já no formato que o formulário aceita', async () => {
    const service = {
      businessTypes: vi.fn(() => of([])),
      findByCnpjInBrasilApi: vi.fn(() =>
        of({
          legalName: 'Kassime Auto Pecas Ltda',
          tradeName: 'Kassime',
          postalCode: '85851030',
          street: 'Marechal Deodoro da Fonseca',
          streetNumber: '620',
          neighborhood: 'Centro',
          city: 'Foz do Iguacu',
          state: 'PR',
          phone: '4535721512 / 4599998888',
          email: ' Contato@Kassime.com.br ',
        }),
      ),
    };
    await TestBed.configureTestingModule({
      imports: [CompanyForm],
      providers: [provideRouter([]), { provide: CompanyService, useValue: service }],
    }).compileComponents();
    const form = TestBed.createComponent(CompanyForm).componentInstance;

    form.form.controls.cnpj.setValue('11.222.333/0001-81');
    form.searchByCnpj();

    expect(form.form.controls.postalCode.value).toBe('85851-030');
    expect(form.form.controls.phone.value).toBe('(45) 3572-1512');
    expect(form.form.controls.email.value).toBe('contato@kassime.com.br');
    expect(form.form.controls.postalCode.valid).toBe(true);
    expect(form.form.controls.phone.valid).toBe(true);
  });

  it('vindo do painel com ?cnpj, preenche e busca sozinho', async () => {
    const service = { businessTypes: vi.fn(() => of([])), findByCnpjInBrasilApi: vi.fn(() => of({ legalName: 'Empresa X', postalCode: '85851030', phone: '4535721512' })) };
    await TestBed.configureTestingModule({
      imports: [CompanyForm],
      providers: [
        provideRouter([]),
        { provide: CompanyService, useValue: service },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({}), queryParamMap: convertToParamMap({ cnpj: '11222333000181' }) } } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(CompanyForm);
    fixture.detectChanges();

    expect(fixture.componentInstance.form.controls.cnpj.value).toBe('11.222.333/0001-81');
    expect(service.findByCnpjInBrasilApi).toHaveBeenCalledWith('11.222.333/0001-81');
    expect(fixture.componentInstance.form.controls.legalName.value).toBe('Empresa X');
  });

  it('mostra as categorias do tipo escolhido e envia o tipo no cadastro', async () => {
    const types = [
      { code: 'GERAL', name: 'Geral', description: 'Para qualquer negócio.', categories: [{ name: 'Vendas', type: 'ENTRADA' }] },
      {
        code: 'ALIMENTACAO', name: 'Restaurante e alimentação', description: 'Restaurante e delivery.',
        categories: [{ name: 'Delivery', type: 'ENTRADA' }, { name: 'Insumos e alimentos', type: 'SAIDA' }, { name: 'Gás', type: 'SAIDA' }],
      },
    ];
    const service = { businessTypes: vi.fn(() => of(types)), create: vi.fn(() => of({ id: 5 })) };
    await TestBed.configureTestingModule({
      imports: [CompanyForm],
      providers: [provideRouter([]), { provide: CompanyService, useValue: service }],
    }).compileComponents();
    const fixture = TestBed.createComponent(CompanyForm);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    const select = element.querySelector<HTMLSelectElement>('#businessType')!;

    select.value = 'ALIMENTACAO';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    const preview = [...element.querySelectorAll('.categories-preview li')].map((li) => li.textContent?.trim());
    expect(preview).toEqual(['Delivery', 'Insumos e alimentos', 'Gás']);
    expect(element.querySelector('.form-text')?.textContent).toContain('Restaurante e delivery.');

    fixture.componentInstance.form.patchValue({
      legalName: 'Sabor Caseiro Ltda', tradeName: 'Sabor Caseiro', cnpj: '11.222.333/0001-81',
      postalCode: '85851-030', street: 'Rua A', streetNumber: '1', neighborhood: 'Centro', city: 'Foz do Iguaçu',
      state: 'PR', phone: '(45) 3572-1512', email: 'contato@saborcaseiro.com.br',
    });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    fixture.componentInstance.save();
    expect(service.create).toHaveBeenCalledWith(expect.objectContaining({ businessType: 'ALIMENTACAO' }));
    expect(navigate).toHaveBeenCalledWith(['/dashboard']);
  });
});
