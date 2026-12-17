package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.exception.BusinessRuleException;
import br.edu.uniamerica.parceiro_auto.repository.BankAccountRepository;
import br.edu.uniamerica.parceiro_auto.repository.CompanyInviteRepository;
import br.edu.uniamerica.parceiro_auto.repository.TaxSettingRepository;
import br.edu.uniamerica.parceiro_auto.repository.TransactionCategoryRepository;
import br.edu.uniamerica.parceiro_auto.repository.TransactionRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserCompanyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Uma empresa so sai do sistema sem historico financeiro. O que o proprio cadastro cria
// (categorias padrao, vinculos dos membros, convites e configuracao do DAS) sai junto, na mesma transacao.
@Component
@RequiredArgsConstructor
public class CompanyRemoval {

    static final String HAS_FINANCIAL_DATA =
            "Esta empresa tem contas bancárias ou lançamentos. Exclua-os antes ou desative a empresa para guardar o histórico.";

    private final BankAccountRepository bankAccountRepository;
    private final TransactionRepository transactionRepository;
    private final TransactionCategoryRepository categoryRepository;
    private final UserCompanyRepository userCompanyRepository;
    private final TaxSettingRepository taxSettingRepository;
    private final CompanyInviteRepository inviteRepository;

    @Transactional
    public void removeSetupData(Company company) {
        if (bankAccountRepository.existsByCompany(company) || transactionRepository.existsByCompany(company)) {
            throw new BusinessRuleException(HAS_FINANCIAL_DATA);
        }
        taxSettingRepository.findByCompany(company).ifPresent(taxSettingRepository::delete);
        categoryRepository.deleteAll(categoryRepository.findByCompanyOrderByName(company));
        userCompanyRepository.deleteByCompany(company);
        inviteRepository.deleteByCompany(company);
    }
}
