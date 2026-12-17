import { Component, DestroyRef, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Logo } from '../../shared/logo/logo';
import { EmailStep } from '../../shared/code-flow/email-step';
import { ResendActions } from '../../shared/code-flow/resend-actions';
import { AuthService } from '../../services/auth.service';
import { ResendTimer } from '../../shared/resend-timer';
import { EMAIL_PATTERN } from '../register/registration-rules';

/** Entrar sem senha: um código de 6 números chega no e-mail e, digitado, já entra. */
@Component({
  selector: 'app-login-code',
  imports: [FormsModule, RouterLink, Logo, EmailStep, ResendActions],
  templateUrl: './login-code.component.html',
})
export class LoginCodeComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly resendTimer = new ResendTimer(inject(DestroyRef));
  private readonly codeInput = viewChild<ElementRef<HTMLInputElement>>('codeInput');

  readonly email = signal(inject(ActivatedRoute).snapshot.queryParamMap.get('email') ?? '');
  readonly code = signal('');
  readonly codeSent = signal(false);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly canResend = this.resendTimer.canResend;
  readonly countdown = this.resendTimer.countdown;

  sendCode(): void {
    if (this.loading() || !this.canResend()) return;
    if (!EMAIL_PATTERN.test(this.email().trim())) {
      this.error.set('Informe um e-mail válido, como nome@empresa.com.br.');
      return;
    }
    this.error.set(null);
    this.loading.set(true);
    this.auth.requestLoginCode(this.email()).subscribe({
      next: () => {
        this.loading.set(false);
        this.codeSent.set(true);
        this.resendTimer.start();
        setTimeout(() => this.codeInput()?.nativeElement.focus());
      },
      error: (err: Error) => {
        this.loading.set(false);
        this.error.set(err.message);
      },
    });
  }

  /** Só números; com os 6 digitados, entra sozinho. */
  onCodeInput(value: string): void {
    const digits = value.replace(/\D/g, '').slice(0, 6);
    this.code.set(digits);
    this.error.set(null);
    if (digits.length === 6) this.confirm();
  }

  confirm(): void {
    if (this.code().length !== 6 || this.loading()) return;
    this.loading.set(true);
    this.auth.loginWithCode(this.email(), this.code()).subscribe({
      next: () => {
        this.loading.set(false);
        this.router.navigate(['/dashboard']);
      },
      error: (err: Error) => {
        this.loading.set(false);
        this.code.set('');
        this.error.set(err.message);
        setTimeout(() => this.codeInput()?.nativeElement.focus());
      },
    });
  }

  useAnotherEmail(): void {
    this.codeSent.set(false);
    this.code.set('');
    this.error.set(null);
  }
}
