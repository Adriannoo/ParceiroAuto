import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Logo } from '../../shared/logo/logo';
import {
  FormBuilder,
  FormGroup,
  Validators,
  AbstractControl,
  ValidationErrors,
  ReactiveFormsModule,
} from '@angular/forms';
import { CommonModule } from '@angular/common';
import { RouterLink, Router } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { EMAIL_PATTERN, PASSWORD_RULES, strongPassword, suggestEmail } from './registration-rules';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [ReactiveFormsModule, CommonModule, RouterLink, Logo],
  templateUrl: './register.component.html',
  styleUrl: './register.component.scss',
})
export class RegisterComponent {
  private authService = inject(AuthService);
  private router = inject(Router);
  private fb = inject(FormBuilder);

  readonly rules = PASSWORD_RULES;
  form: FormGroup = this.fb.group(
    {
      name: ['', [Validators.required, Validators.minLength(3), Validators.maxLength(100)]],
      email: ['', [Validators.required, Validators.pattern(EMAIL_PATTERN), Validators.maxLength(50)]],
      password: ['', [Validators.required, Validators.maxLength(100), strongPassword]],
      confirmPassword: ['', [Validators.required]]
    },
    {
      validators: this.passwordsMatch
    }
  );
  formSubmitted = signal(false);
  loading = signal(false);
  error = signal<string | null>(null);

  /** Senha atual, para acender as regras enquanto a pessoa digita. */
  readonly passwordValue = toSignal(this.form.controls['password'].valueChanges, { initialValue: '' });
  readonly emailValue = toSignal(this.form.controls['email'].valueChanges, { initialValue: '' });

  ruleMet(test: (value: string) => boolean): boolean {
    return test(String(this.passwordValue() ?? ''));
  }

  metCount(): number {
    return this.rules.filter((rule) => this.ruleMet(rule.test)).length;
  }

  emailSuggestion(): string | null {
    return suggestEmail(String(this.emailValue() ?? ''));
  }

  useSuggestion(email: string): void {
    this.form.controls['email'].setValue(email);
  }

  get nameControl() {
    return this.form.get('name');
  }

  get emailControl() {
    return this.form.get('email');
  }

  get passwordControl() {
    return this.form.get('password');
  }

  get confirmPasswordControl() {
    return this.form.get('confirmPassword');
  }

  passwordsMatch(group: AbstractControl): ValidationErrors | null {
    const password = group.get('password')?.value;
    const confirmPassword = group.get('confirmPassword')?.value;

    if (!password || !confirmPassword) {
      return null;
    }

    return password === confirmPassword ? null : { passwordsNotMatch: true };
  }

  submit() {
    this.error.set(null);
    this.formSubmitted.set(true);

    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.loading.set(true);

    const { name, email, password } = this.form.value;

    this.authService.register({
      name,
      email: String(email).trim().toLowerCase(),
      password: password,
    }).subscribe({
      next: (pending) => {
        this.loading.set(false);
        // A conta só entra depois do código que chegou no e-mail.
        this.router.navigate(['/verify-email'], { queryParams: { email: pending.login } });
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(err.message);
      },
    });
  }

  clearError(): void {
    this.error.set(null);
  }
}
