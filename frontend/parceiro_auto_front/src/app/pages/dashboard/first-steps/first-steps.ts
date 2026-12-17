import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { formatCnpj } from '../../companies/company.validators';

export type FirstStep = 1 | 2 | 3;

interface StepInfo {
  n: FirstStep;
  title: string;
  text: string;
}

const STEPS: readonly StepInfo[] = [
  { n: 1, title: 'Empresa', text: 'CNPJ, regime e endereço. As categorias de lançamento já vêm prontas.' },
  { n: 2, title: 'Conta e saldo de hoje', text: 'Banco e quanto tem nele agora. É o ponto de partida da previsão.' },
  { n: 3, title: 'Primeiro lançamento', text: 'Escreva "venda 180 pix hoje" na linha de lançamento rápido.' },
];

/**
 * Trilha de três passos do começo: empresa, conta e primeiro lançamento.
 * No passo 1 ocupa a tela; nos passos 2 e 3 vira um aviso compacto acima do painel.
 */
@Component({
  selector: 'app-first-steps',
  imports: [RouterLink],
  templateUrl: './first-steps.html',
  styleUrl: './first-steps.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FirstSteps {
  private router = inject(Router);

  /** Passo em que a pessoa está agora. */
  step = input.required<FirstStep>();

  protected readonly steps = STEPS;
  protected readonly current = computed(() => STEPS[this.step() - 1]);
  protected readonly cnpj = signal('');
  protected readonly cnpjDigits = computed(() => this.cnpj().replace(/\D/g, ''));

  protected onCnpjInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    input.value = formatCnpj(input.value);
    this.cnpj.set(input.value);
  }

  /** Leva ao cadastro com o CNPJ já preenchido; lá a busca na Receita roda sozinha. */
  protected searchCnpj(): void {
    if (this.cnpjDigits().length !== 14) return;
    this.router.navigate(['/companies/new'], { queryParams: { cnpj: this.cnpjDigits() } });
  }
}
