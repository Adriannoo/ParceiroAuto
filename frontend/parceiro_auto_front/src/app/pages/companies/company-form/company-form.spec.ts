import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';

import { CompanyService } from '../company.service';
import { CompanyForm } from './company-form';

describe('Buscar CNPJ', () => {
  it('dados da Receita entram já no formato que o formulário aceita', async () => {
    const service = {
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
});
