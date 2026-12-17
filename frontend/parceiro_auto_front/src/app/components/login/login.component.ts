import { Component, computed, inject, signal } from '@angular/core';
import { Logo } from '../../shared/logo/logo';
import { ActivatedRoute, Router, RouterLink } from '@angular/router'
import { FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { AuthService, EmailNotConfirmedError } from '../../services/auth.service';

@Component({
  selector: 'app-login',
  imports: [RouterLink, FormsModule, CommonModule, Logo],
  templateUrl: './login.component.html',
})
export class LoginComponent {
  private authService = inject(AuthService);
  private router = inject(Router);

  email = signal('');
  password = signal('');
  loading = signal(false);
  error = signal<string | null>(null);
  /** Leva o e-mail já digitado para "Esqueci a senha" e "Entrar com código". */
  emailParam = computed(() => (this.email().trim() ? { email: this.email().trim() } : {}));

  constructor() {
    if (inject(ActivatedRoute).snapshot.queryParamMap.get('motivo') === 'expirada') {
      this.error.set('Sessão expirada, entre novamente');
    }
  }

  login(): void {
    this.error.set(null);
    this.loading.set(true);

    const emailValue = this.email().trim();
    const passwordValue = this.password();

    if (!emailValue || !passwordValue) {
      this.error.set('Email e senha são obrigatórios');
      this.loading.set(false);
      return;
    }

    this.authService.login(emailValue, passwordValue).subscribe({
      next: () => {
        this.loading.set(false);
        this.router.navigate(['/dashboard']);
      },
      error: (err) => {
        this.loading.set(false);
        if (err instanceof EmailNotConfirmedError) {
          // Senha certa, e-mail pendente: o servidor já reenviou o código.
          this.router.navigate(['/verify-email'], { queryParams: { email: err.email } });
          return;
        }
        this.error.set(err.message);
      },
    });
  }

  clearError(): void {
    this.error.set(null);
  }
}
