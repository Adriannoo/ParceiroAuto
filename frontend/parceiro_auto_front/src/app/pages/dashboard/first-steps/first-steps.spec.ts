import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { vi } from 'vitest';

import { FirstSteps } from './first-steps';

describe('Trilha do começo', () => {
  function render(step: 1 | 2 | 3) {
    TestBed.configureTestingModule({ imports: [FirstSteps], providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(FirstSteps);
    fixture.componentRef.setInput('step', step);
    fixture.detectChanges();
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  it('passo 1: CNPJ completo leva ao cadastro já com o número', () => {
    const { fixture, element } = render(1);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const input = element.querySelector<HTMLInputElement>('#first-steps-cnpj')!;
    const button = element.querySelector<HTMLButtonElement>('button[type="submit"]')!;

    input.value = '1122233300';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(button.disabled).toBe(true);

    input.value = '11222333000181';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(input.value).toBe('11.222.333/0001-81');
    button.click();

    expect(navigate).toHaveBeenCalledWith(['/companies/new'], { queryParams: { cnpj: '11222333000181' } });
    expect(element.querySelectorAll('.trail li.later').length).toBe(2);
  });

  it('passo 2: aviso compacto com o próximo passo e o atalho para a conta', () => {
    const { element } = render(2);
    expect(element.querySelector('h2')?.textContent).toContain('Conta e saldo de hoje');
    expect(element.querySelector('a.btn')?.getAttribute('href')).toBe('/bank-accounts/new');
    expect(element.querySelectorAll('.dots li.done').length).toBe(1);
  });

  it('passo 3: pede o primeiro lançamento, sem botão extra', () => {
    const { element } = render(3);
    expect(element.querySelector('h2')?.textContent).toContain('Primeiro lançamento');
    expect(element.querySelector('a.btn')).toBeNull();
  });
});
