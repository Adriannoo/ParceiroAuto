package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.TaxSetting;
import br.edu.uniamerica.parceiro_auto.exception.BusinessRuleException;
import br.edu.uniamerica.parceiro_auto.repository.BankAccountRepository;
import br.edu.uniamerica.parceiro_auto.repository.CompanyInviteRepository;
import br.edu.uniamerica.parceiro_auto.repository.TaxSettingRepository;
import br.edu.uniamerica.parceiro_auto.repository.TransactionCategoryRepository;
import br.edu.uniamerica.parceiro_auto.repository.TransactionRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserCompanyRepository;
import br.edu.uniamerica.parceiro_auto.service.CompanyRemoval;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// O que impede a exclusao da empresa e o que sai junto com ela.
class CompanyRemovalTest {

    private final BankAccountRepository accounts = mock(BankAccountRepository.class);
    private final TransactionRepository transactions = mock(TransactionRepository.class);
    private final TransactionCategoryRepository categories = mock(TransactionCategoryRepository.class);
    private final UserCompanyRepository links = mock(UserCompanyRepository.class);
    private final TaxSettingRepository taxSettings = mock(TaxSettingRepository.class);
    private final CompanyInviteRepository invites = mock(CompanyInviteRepository.class);
    private final CompanyRemoval removal = new CompanyRemoval(accounts, transactions, categories, links, taxSettings, invites);
    private final Company company = new Company();

    @Test
    void companyWithTransactionsButNoBankAccountIsKept() {
        when(transactions.existsByCompany(company)).thenReturn(true);

        assertThatThrownBy(() -> removal.removeSetupData(company)).isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(categories, links, taxSettings);
    }

    @Test
    void companyWithBankAccountIsKept() {
        when(accounts.existsByCompany(company)).thenReturn(true);

        assertThatThrownBy(() -> removal.removeSetupData(company)).isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(transactions, categories, links, taxSettings);
    }

    @Test
    void cleanCompanyTakesItsTaxSettingCategoriesAndLinksAlong() {
        TaxSetting setting = new TaxSetting();
        when(taxSettings.findByCompany(company)).thenReturn(Optional.of(setting));
        when(categories.findByCompanyOrderByName(company)).thenReturn(List.of());

        removal.removeSetupData(company);

        verify(taxSettings).delete(setting);
        verify(categories).deleteAll(List.of());
        verify(links).deleteByCompany(company);
        verify(invites).deleteByCompany(company);
    }

    @Test
    void cleanCompanyWithoutTaxSettingStillGoes() {
        when(taxSettings.findByCompany(company)).thenReturn(Optional.empty());

        removal.removeSetupData(company);

        verify(taxSettings, never()).delete(any());
        verify(links).deleteByCompany(company);
        verify(invites).deleteByCompany(company);
    }
}
