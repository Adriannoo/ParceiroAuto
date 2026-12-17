import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { Observable } from 'rxjs';
import { Account, AccountService, ReceivedInvite } from '../../services/account.service';
import { CompanyService } from '../companies/company.service';
import { roleLabel } from '../companies/members.service';
import { Dialog } from '../../shared/dialog/dialog';
import { ToastService } from '../../shared/toast/toast.service';
import { EMAIL_PATTERN, PASSWORD_RULES } from '../../components/register/registration-rules';

type Editing = 'none' | 'email' | 'email-code' | 'password';

/** "Sua conta": convites recebidos, nome, e-mail, senha, aparelhos conectados e exclusão. */
@Component({
  selector: 'app-account',
  imports: [FormsModule, DatePipe, Dialog],
  templateUrl: './account.html',
  styleUrl: './account.scss',
})
export class AccountPage implements OnInit {
  private readonly accounts = inject(AccountService);
  private readonly companies = inject(CompanyService);
  private readonly toasts = inject(ToastService);
  private readonly router = inject(Router);

  readonly rules = PASSWORD_RULES;
  readonly roleLabel = roleLabel;

  readonly account = signal<Account | null>(null);
  readonly invites = signal<ReceivedInvite[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly editing = signal<Editing>('none');

  readonly name = signal('');
  readonly newEmail = signal('');
  readonly emailCode = signal('');
  readonly currentPassword = signal('');
  readonly newPassword = signal('');
  readonly deleteOpen = signal(false);
  readonly deletePassword = signal('');
  readonly deleteError = signal<string | null>(null);

  readonly nameChanged = computed(() => {
    const typed = this.name().trim();
    return typed.length > 0 && typed !== (this.account()?.name ?? '');
  });
  readonly metCount = computed(() => this.rules.filter(rule => rule.test(this.newPassword())).length);
  readonly passwordReady = computed(() => this.currentPassword().length > 0 && this.metCount() === this.rules.length);

  ngOnInit(): void {
    this.accounts.account().subscribe({
      next: account => {
        this.account.set(account);
        this.name.set(account.name ?? '');
        this.loading.set(false);
      },
      error: (err: Error) => {
        this.error.set(err.message);
        this.loading.set(false);
      },
    });
    this.loadInvites();
  }

  ruleMet(test: (value: string) => boolean): boolean {
    return test(this.newPassword());
  }

  saveName(): void {
    if (!this.nameChanged() || this.busy()) return;
    this.run(this.accounts.rename(this.name()), account => {
      this.account.set(account);
      this.toasts.show('Nome salvo.');
    });
  }

  edit(what: Editing): void {
    this.error.set(null);
    this.currentPassword.set('');
    this.newPassword.set('');
    this.emailCode.set('');
    this.editing.set(what);
  }

  requestEmailChange(): void {
    if (!EMAIL_PATTERN.test(this.newEmail().trim())) {
      this.error.set('Informe um e-mail válido, como nome@empresa.com.br.');
      return;
    }
    this.run(this.accounts.requestEmailChange(this.currentPassword(), this.newEmail()), () => {
      this.currentPassword.set('');
      this.editing.set('email-code');
    });
  }

  onEmailCode(value: string): void {
    const digits = value.replace(/\D/g, '').slice(0, 6);
    this.emailCode.set(digits);
    this.error.set(null);
    if (digits.length === 6) this.confirmEmailChange();
  }

  confirmEmailChange(): void {
    if (this.emailCode().length !== 6 || this.busy()) return;
    this.run(this.accounts.confirmEmailChange(this.emailCode()), user => {
      this.account.update(account => account && { ...account, login: user.login });
      this.editing.set('none');
      this.toasts.show('E-mail trocado. O endereço antigo recebeu um aviso.');
    }, () => this.emailCode.set(''));
  }

  changePassword(): void {
    if (!this.passwordReady() || this.busy()) return;
    this.run(this.accounts.changePassword(this.currentPassword(), this.newPassword()), () => {
      this.edit('none');
      this.reloadAccount();
      this.toasts.show('Senha trocada. Os outros aparelhos foram desconectados.');
    });
  }

  logoutEverywhere(): void {
    if (this.busy()) return;
    this.run(this.accounts.logoutEverywhere(), () => this.toasts.show('Os outros aparelhos foram desconectados.'));
  }

  accept(invite: ReceivedInvite): void {
    this.run(this.accounts.acceptInvite(invite.id), () => {
      this.invites.update(list => list.filter(item => item.id !== invite.id));
      this.companies.notifyChanged();
      this.toasts.show(`Você agora participa de ${invite.companyName}.`);
    });
  }

  decline(invite: ReceivedInvite): void {
    this.run(this.accounts.declineInvite(invite.id), () => {
      this.invites.update(list => list.filter(item => item.id !== invite.id));
      this.toasts.show('Convite recusado.');
    });
  }

  openDelete(): void {
    this.deletePassword.set('');
    this.deleteError.set(null);
    this.deleteOpen.set(true);
  }

  confirmDelete(): void {
    if (!this.deletePassword() || this.busy()) return;
    this.busy.set(true);
    this.accounts.deleteAccount(this.deletePassword()).subscribe({
      next: () => {
        this.busy.set(false);
        this.deleteOpen.set(false);
        this.toasts.show('Conta excluída.');
        this.router.navigate(['/login']);
      },
      error: (err: Error) => {
        this.busy.set(false);
        this.deleteError.set(err.message);
      },
    });
  }

  private loadInvites(): void {
    this.accounts.invites().subscribe({ next: list => this.invites.set(list), error: () => this.invites.set([]) });
  }

  private reloadAccount(): void {
    this.accounts.account().subscribe({ next: account => this.account.set(account), error: () => undefined });
  }

  private run<T>(request: Observable<T>, done: (value: T) => void, failed?: () => void): void {
    this.error.set(null);
    this.busy.set(true);
    request.subscribe({
      next: value => {
        this.busy.set(false);
        done(value);
      },
      error: (err: Error) => {
        this.busy.set(false);
        this.error.set(err.message);
        failed?.();
      },
    });
  }
}
