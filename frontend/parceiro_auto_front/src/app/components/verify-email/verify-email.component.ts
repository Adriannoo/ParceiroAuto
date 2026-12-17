import { Component, DestroyRef, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Logo } from '../../shared/logo/logo';
import { AuthService } from '../../services/auth.service';
import { ResendTimer } from '../../shared/resend-timer';

export { RESEND_SECONDS } from '../../shared/resend-timer';

/** Tela do código de 6 números enviado no cadastro (ou num login com e-mail pendente). */
@Component({
  selector: 'app-verify-email',
  imports: [FormsModule, RouterLink, Logo],
  templateUrl: './verify-email.component.html',
})
export class VerifyEmailComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly email = inject(ActivatedRoute).snapshot.queryParamMap.get('email') ?? '';
  readonly code = signal('');
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly notice = signal<string | null>(null);
  private readonly resendTimer = new ResendTimer(this.destroyRef);
  readonly canResend = this.resendTimer.canResend;
  readonly countdown = this.resendTimer.countdown;

  private readonly codeInput = viewChild<ElementRef<HTMLInputElement>>('codeInput');

  ngOnInit(): void {
    if (!this.email) {
      this.router.navigate(['/register']);
      return;
    }
    this.resendTimer.start();
  }

  /** Só números; com os 6 digitados, confere sozinho. */
  onCodeInput(value: string): void {
    const digits = value.replace(/\D/g, '').slice(0, 6);
    this.code.set(digits);
    this.error.set(null);
    if (digits.length === 6) this.confirm();
  }

  confirm(): void {
    if (this.code().length !== 6 || this.loading()) return;
    this.loading.set(true);
    this.auth.confirmEmail(this.email, this.code()).subscribe({
      next: () => {
        this.loading.set(false);
        this.router.navigate(['/dashboard']);
      },
      error: (err: Error) => {
        this.loading.set(false);
        this.code.set('');
        this.error.set(err.message);
        // O campo volta habilitado no próximo ciclo; o foco fica pronto para tentar de novo.
        setTimeout(() => this.codeInput()?.nativeElement.focus());
      },
    });
  }

  resend(): void {
    if (!this.canResend()) return;
    this.error.set(null);
    this.auth.resendCode(this.email).subscribe({
      next: () => {
        this.notice.set('Código novo enviado. Ele substitui o anterior.');
        this.resendTimer.start();
      },
      error: (err: Error) => this.error.set(err.message),
    });
  }
}
