import { Component, OnInit, inject, signal, computed } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { CurrentCompanyService } from '../../../services/current-company.service';
import { ToastService } from '../../../shared/toast/toast.service';
import { CompanyService } from '../company.service';
import { CompanyRole, MembersService, roleLabel } from '../members.service';
import {
  Company,
  TAX_REGIMES,
  TaxRegime,
  companySizeLabel,
  taxRegimeLabel,
} from '../company.model';

type SortColumn = 'legalName' | 'cnpj' | 'taxRegime' | 'size' | 'city';
type SortDirection = 'asc' | 'desc';

import { Dialog } from '../../../shared/dialog/dialog';
@Component({
  selector: 'app-company-list',
  imports: [FormsModule, RouterLink, Dialog],
  templateUrl: './company-list.html',
  styleUrl: './company-list.scss',
})
export class CompanyList implements OnInit {
  private companyService = inject(CompanyService);
  private currentCompanyService = inject(CurrentCompanyService);
  private toast = inject(ToastService);
  private membersService = inject(MembersService);

  /** Papel de quem está logado em cada empresa: editar e excluir só aparecem para o dono. */
  roles = signal<Map<number, CompanyRole>>(new Map());

  taxRegimes = TAX_REGIMES;

  companies = signal<Company[]>([]);
  loading = signal(false);

  searchTerm = signal('');
  taxRegime = signal<TaxRegime | 'all'>('all');
  status = signal<'all' | 'active' | 'inactive'>('all');

  sortColumn = signal<SortColumn>('legalName');
  sortDirection = signal<SortDirection>('asc');

  companyToDelete = signal<Company | null>(null);
  deleting = signal(false);

  filtered = computed(() => {
    const term = this.searchTerm().trim().toLowerCase();
    const taxRegimeFilter = this.taxRegime();
    const statusFilter = this.status();
    const column = this.sortColumn();
    const direction = this.sortDirection() === 'asc' ? 1 : -1;

    const list = this.companies()
      .filter((e) => taxRegimeFilter === 'all' || e.taxRegime === taxRegimeFilter)
      .filter((e) =>
        statusFilter === 'all' ? true : e.active === (statusFilter === 'active'),
      )
      .filter(
        (e) =>
          !term ||
          e.legalName.toLowerCase().includes(term) ||
          e.tradeName.toLowerCase().includes(term) ||
          e.cnpj.includes(term),
      );

    return [...list].sort(
      (a, b) => String(a[column]).localeCompare(String(b[column]), 'pt-BR') * direction,
    );
  });

  totalActive = computed(() => this.companies().filter((e) => e.active).length);

  ngOnInit(): void {
    this.load();
    this.membersService.myRoles().subscribe({ next: (roles) => this.roles.set(roles), error: () => undefined });
  }

  /** Sem a resposta dos papéis, mostra as ações: o servidor recusa o que não for permitido. */
  isOwner(company: Company): boolean {
    const role = this.roles().get(company.id);
    return role === undefined || role === 'OWNER';
  }

  roleLabel(company: Company): string {
    return roleLabel(this.roles().get(company.id) ?? '');
  }

  load(): void {
    this.loading.set(true);

    this.companyService.list().subscribe({
      next: (companies) => {
        this.companies.set(companies);
        this.currentCompanyService.ensureCompany(companies.filter(company => company.active).map(company => company.id));
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  sortBy(column: SortColumn): void {
    if (this.sortColumn() === column) {
      this.sortDirection.set(this.sortDirection() === 'asc' ? 'desc' : 'asc');
      return;
    }

    this.sortColumn.set(column);
    this.sortDirection.set('asc');
  }

  sortArrow(column: SortColumn): string {
    if (this.sortColumn() !== column) {
      return '';
    }

    return this.sortDirection() === 'asc' ? '▲' : '▼';
  }

  taxRegimeLabel(e: Company): string {
    return taxRegimeLabel(e.taxRegime);
  }

  companySizeLabel(e: Company): string {
    return companySizeLabel(e.size);
  }

  hasFilters(): boolean {
    return this.searchTerm() !== '' || this.taxRegime() !== 'all' || this.status() !== 'all';
  }

  clearFilters(): void {
    this.searchTerm.set('');
    this.taxRegime.set('all');
    this.status.set('all');
  }

  openConfirmation(company: Company): void {
    this.companyToDelete.set(company);
  }

  closeConfirmation(): void {
    if (this.deleting()) {
      return;
    }

    this.companyToDelete.set(null);
  }

  confirmDeletion(): void {
    const company = this.companyToDelete();

    if (!company || this.deleting()) {
      return;
    }

    this.deleting.set(true);
    this.companyService.delete(company.id).subscribe({
      next: () => {
        this.deleting.set(false);
        this.closeConfirmation();
        this.load();
        this.toast.show(`Empresa excluída: ${company.tradeName || company.legalName}.`);
      },
      error: (response: { status?: number; error?: { mensagem?: string } }) => {
        this.deleting.set(false);
        const reason = response.status === 409 ? response.error?.mensagem : undefined;
        this.toast.show(reason ?? 'Não foi possível excluir a empresa. Tente de novo em instantes.', 'error');
      },
    });
  }
}
