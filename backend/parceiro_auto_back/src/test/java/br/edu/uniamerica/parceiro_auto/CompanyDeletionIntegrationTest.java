package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.dto.company.CompanyRequestDTO;
import br.edu.uniamerica.parceiro_auto.entity.BankAccount;
import br.edu.uniamerica.parceiro_auto.entity.BusinessType;
import br.edu.uniamerica.parceiro_auto.entity.BusinessTypeCategory;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.enums.CompanySize;
import br.edu.uniamerica.parceiro_auto.entity.enums.LegalNature;
import br.edu.uniamerica.parceiro_auto.entity.enums.TaxRegime;
import br.edu.uniamerica.parceiro_auto.exception.BusinessRuleException;
import br.edu.uniamerica.parceiro_auto.repository.BankAccountRepository;
import br.edu.uniamerica.parceiro_auto.repository.BusinessTypeRepository;
import br.edu.uniamerica.parceiro_auto.repository.CompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.TransactionCategoryRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.CompanyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Empresa recem-cadastrada (com categorias padrao e vinculo de dono) sai do banco de verdade;
// empresa com conta bancaria e recusada com mensagem clara, sem apagar nada.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:companydeletion;NON_KEYWORDS=TRANSACTION,VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "spring.jpa.open-in-view=false", "integrations.brasil-api.url=http://127.0.0.1:1"
})
class CompanyDeletionIntegrationTest {

    @Autowired CompanyService companyService;
    @Autowired CompanyRepository companies;
    @Autowired TransactionCategoryRepository categories;
    @Autowired BankAccountRepository accounts;
    @Autowired UserRepository users;
    @Autowired BusinessTypeRepository businessTypes;

    // Sem Flyway nos testes: o tipo "Geral" que a migration V6 traz e criado aqui.
    @BeforeEach
    void generalBusinessType() {
        if (businessTypes.findByCodeAndActiveTrue("GERAL").isPresent()) {
            return;
        }
        BusinessType general = new BusinessType();
        general.setCode("GERAL");
        general.setName("Geral");
        general.setDescription("Para qualquer negócio.");
        general.setPosition(1);
        BusinessTypeCategory sales = new BusinessTypeCategory();
        sales.setBusinessType(general);
        sales.setName("Vendas");
        sales.setType(TransactionType.ENTRADA);
        sales.setPosition(1);
        general.getCategories().add(sales);
        businessTypes.saveAndFlush(general);
    }

    @Test
    void deletesFreshCompanyWithDefaultCategoriesAndOwnerLink() {
        Company company = companyService.createCompany(request("11222333000181"), owner().getId());
        assertThat(categories.findByCompanyOrderByName(company)).isNotEmpty();

        companyService.deleteCompany(company.getId());

        assertThat(companies.findById(company.getId())).isEmpty();
        assertThat(categories.findByCompanyOrderByName(company)).isEmpty();
    }

    @Test
    void refusesCompanyWithBankAccountAndKeepsEverything() {
        Company company = companyService.createCompany(request("04252011000110"), owner().getId());
        BankAccount account = new BankAccount();
        account.setCompany(company);
        account.setBankName("Banco do Brasil");
        account.setBranch("1234");
        account.setAccountNumber("56789-0");
        account.setAccountType("CORRENTE");
        account.setDefaultAccount(true);
        account.setBalance(new BigDecimal("100.00"));
        accounts.saveAndFlush(account);

        assertThatThrownBy(() -> companyService.deleteCompany(company.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("contas bancárias ou lançamentos");
        assertThat(companies.findById(company.getId())).isPresent();
        assertThat(categories.findByCompanyOrderByName(company)).isNotEmpty();
    }

    private User owner() {
        User user = new User();
        user.setLogin("dono-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com");
        user.setName("Dono");
        user.setPassword("{noop}x");
        return users.saveAndFlush(user);
    }

    private static CompanyRequestDTO request(String cnpj) {
        return new CompanyRequestDTO(cnpj, "Empresa Teste Ltda", "Empresa Teste", null,
                LegalNature.LTDA, TaxRegime.SIMPLES_NACIONAL, CompanySize.ME, "85801-000",
                "Avenida Brasil", "123", null, "Centro", "Cascavel", "PR",
                "(45) 3030-1234", "contato@example.com", true, null);
    }
}
