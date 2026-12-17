import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Logo } from '../../shared/logo/logo';
import { EmailStep } from '../../shared/code-flow/email-step';
import { ResendActions } from '../../shared/code-flow/resend-actions';
import { AuthService } from '../../services/auth.service';
import { ResendTimer } from '../../shared/resend-timer';
import { ToastService } from '../../shared/toast/toast.service';
import { EMAIL_PATTERN, PASSWORD_RULES } from '../register/registration-rules';

/**
 * "Esqueci a senha": manda um código para o e-mail e, na mesma tela, recebe o código e a senha nova.
 * Também conclui a recuperação pedida pelo dono da empresa (o e-mail é o endereço novo).
 */
@Component({
  selector: 'app-password-reset',
  imports: [FormsModule, RouterLink, Logo, EmailStep, ResendActions],
  templateUrl: './password-reset.component.html',
})
export class PasswordResetComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toasts = inject(ToastService);
  private readonly resendTimer = new ResendTimer(inject(DestroyRef));

  readonly rules = PASSWORD_RULES;
  readonly email = signal(inject(ActivatedRoute).snapshot.queryParamMap.get('email') ?? '');
  readonly code = signal('');
  readonly password = signal('');
  readonly codeSent = signal(false);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly canResend = this.resendTimer.canResend;
  readonly countdown = this.resendTimer.countdown;
  readonly metCount = computed(() => this.rules.filter((rule) => rule.test(this.password())).length);
  readonly ready = computed(() => this.code().length === 6 && this.metCount() === this.rules.length);

  ruleMet(test: (value: string) => boolean): boolean {
    return test(this.password());
  }

  onCodeInput(value: string): void {
    this.code.set(value.replace(/\D/g, '').slice(0, 6));
    this.error.set(null);
  }

  sendCode(): void {
    if (this.loading() || !this.canResend()) return;
    if (!EMAIL_PATTERN.test(this.email().trim())) {
      this.error.set('Informe um e-mail válido, como nome@empresa.com.br.');
      return;
    }
    this.error.set(null);
    this.loading.set(true);
    this.auth.requestPasswordReset(this.email()).subscribe({
      next: () => {
        this.loading.set(false);
        this.codeSent.set(true);
        this.resendTimer.start();
      },
      error: (err: Error) => {
        this.loading.set(false);
        this.error.set(err.message);
      },
    });
  }

  save(): void {
    if (!this.ready() || this.loading()) return;
    this.loading.set(true);
    this.auth.resetPassword(this.email(), this.code(), this.password()).subscribe({
      next: () => {
        this.loading.set(false);
        this.toasts.show('Senha nova salva. Os outros aparelhos foram desconectados.');
        this.router.navigate(['/dashboard']);
      },
      error: (err: Error) => {
        this.loading.set(false);
        this.code.set('');
        this.error.set(err.message);
      },
    });
  }

  useAnotherEmail(): void {
    this.codeSent.set(false);
    this.code.set('');
    this.error.set(null);
  }
}
