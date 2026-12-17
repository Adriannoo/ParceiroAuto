import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { CompanyService } from '../company.service';
import { CompanyRole, Member, Members, MembersService, ROLE_OPTIONS, roleLabel } from '../members.service';
import { Dialog } from '../../../shared/dialog/dialog';
import { ToastService } from '../../../shared/toast/toast.service';
import { EMAIL_PATTERN } from '../../../components/register/registration-rules';

/** Pessoas da empresa: quem participa, com qual papel, convites e recuperação de acesso pelo dono. */
@Component({
  selector: 'app-company-members',
  imports: [FormsModule, RouterLink, Dialog],
  templateUrl: './company-members.html',
  styleUrl: './company-members.scss',
})
export class CompanyMembers implements OnInit {
  private readonly service = inject(MembersService);
  private readonly companies = inject(CompanyService);
  private readonly toasts = inject(ToastService);
  private readonly router = inject(Router);

  readonly companyId = Number(inject(ActivatedRoute).snapshot.paramMap.get('id'));
  readonly roleOptions = ROLE_OPTIONS;
  readonly roleLabel = roleLabel;

  readonly companyName = signal('');
  readonly data = signal<Members | null>(null);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  readonly inviteEmail = signal('');
  readonly inviteRole = signal<CompanyRole>('MANAGER');
  readonly recovering = signal<Member | null>(null);
  readonly recoverEmail = signal('');
  readonly recoverError = signal<string | null>(null);
  readonly removing = signal<Member | null>(null);

  readonly isOwner = computed(() => this.data()?.myRole === 'OWNER');
  readonly inviteHint = computed(() => ROLE_OPTIONS.find(option => option.value === this.inviteRole())?.hint ?? '');

  ngOnInit(): void {
    this.companies.findById(this.companyId).subscribe({
      next: company => this.companyName.set(company.tradeName),
      error: () => undefined,
    });
    this.load();
  }

  load(): void {
    this.service.list(this.companyId).subscribe({
      next: data => {
        this.data.set(data);
        this.loading.set(false);
      },
      error: (err: Error) => {
        this.error.set(err.message);
        this.loading.set(false);
      },
    });
  }

  invite(): void {
    if (!EMAIL_PATTERN.test(this.inviteEmail().trim())) {
      this.error.set('Informe um e-mail válido, como nome@empresa.com.br.');
      return;
    }
    this.run(this.service.invite(this.companyId, this.inviteEmail(), this.inviteRole()), invite => {
      this.data.update(data => data && { ...data, invites: [...data.invites, invite] });
      this.inviteEmail.set('');
      this.toasts.show(`Convite enviado para ${invite.email}.`);
    });
  }

  cancelInvite(inviteId: number): void {
    this.run(this.service.cancelInvite(this.companyId, inviteId), () =>
      this.data.update(data => data && { ...data, invites: data.invites.filter(invite => invite.id !== inviteId) }));
  }

  changeRole(member: Member, role: CompanyRole): void {
    this.run(this.service.changeRole(this.companyId, member.userId, role), () => {
      this.toasts.show('Papel alterado.');
      this.load();
    }, () => this.load());
  }

  confirmRemove(): void {
    const member = this.removing();
    if (!member) return;
    this.run(this.service.remove(this.companyId, member.userId), () => {
      this.removing.set(null);
      if (member.you) {
        this.companies.notifyChanged();
        this.toasts.show(`Você saiu de ${this.companyName() || 'empresa'}.`);
        this.router.navigate(['/companies']);
        return;
      }
      this.toasts.show('Pessoa removida da empresa.');
      this.load();
    }, () => this.removing.set(null));
  }

  openRecover(member: Member): void {
    this.recoverEmail.set('');
    this.recoverError.set(null);
    this.recovering.set(member);
  }

  confirmRecover(): void {
    const member = this.recovering();
    if (!member || this.busy()) return;
    if (!EMAIL_PATTERN.test(this.recoverEmail().trim())) {
      this.recoverError.set('Informe um e-mail válido, como nome@empresa.com.br.');
      return;
    }
    this.busy.set(true);
    this.service.recoverAccess(this.companyId, member.userId, this.recoverEmail()).subscribe({
      next: () => {
        this.busy.set(false);
        this.recovering.set(null);
        this.toasts.show('Código enviado para o e-mail novo. Ele vale por 24 horas.');
      },
      error: (err: Error) => {
        this.busy.set(false);
        this.recoverError.set(err.message);
      },
    });
  }

  displayName(member: Member): string {
    return member.name?.trim() || member.email;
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
