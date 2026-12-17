import { Component, input, model, output } from '@angular/core';
import { FormsModule } from '@angular/forms';

/** Primeiro passo das telas de código: o e-mail para onde o código vai. */
@Component({
  selector: 'app-email-step',
  imports: [FormsModule],
  template: `
    <form (ngSubmit)="submitted.emit()">
      <div class="field-group">
        <label for="email">E-mail</label>
        <input id="email" name="email" type="email" autocomplete="email" placeholder="nome@empresa.com"
          [ngModel]="email()" (ngModelChange)="email.set($event)" [disabled]="loading()" />
      </div>
      <button type="submit" class="auth-submit" [disabled]="loading()">
        {{ loading() ? 'Enviando…' : 'Mandar código' }}
      </button>
    </form>
  `,
})
export class EmailStep {
  readonly email = model.required<string>();
  readonly loading = input(false);
  readonly submitted = output<void>();
}
