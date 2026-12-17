import { Component, input, output } from '@angular/core';

/** Reenviar (com contagem), trocar o e-mail e a dica do spam, iguais em todas as telas de código. */
@Component({
  selector: 'app-resend-actions',
  template: `
    <div class="code-actions">
      @if (canResend()) {
        <button type="button" class="auth-inline" (click)="resend.emit()">Reenviar código</button>
      } @else {
        <span class="wait">Reenviar em {{ countdown() }}</span>
      }
      <button type="button" class="auth-inline" (click)="changeEmail.emit()">Usar outro e-mail</button>
    </div>
    <p class="help-text">Não chegou? Confira a caixa de spam ou de promoções.</p>
  `,
})
export class ResendActions {
  readonly canResend = input.required<boolean>();
  readonly countdown = input.required<string>();
  readonly resend = output<void>();
  readonly changeEmail = output<void>();
}
