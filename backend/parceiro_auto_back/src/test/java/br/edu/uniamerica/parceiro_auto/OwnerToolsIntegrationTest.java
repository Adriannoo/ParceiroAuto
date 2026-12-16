package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.ReconcileHintDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.SpendRequestDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.StatementItemDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxSettingRequestDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.transaction.TransactionRequestDTO;
import br.edu.uniamerica.parceiro_auto.entity.BankAccount;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.TransactionCategory;
import br.edu.uniamerica.parceiro_auto.entity.enums.CompanySize;
import br.edu.uniamerica.parceiro_auto.entity.enums.LegalNature;
import br.edu.uniamerica.parceiro_auto.entity.enums.RecurrenceFrequency;
import br.edu.uniamerica.parceiro_auto.entity.enums.TaxMode;
import br.edu.uniamerica.parceiro_auto.entity.enums.TaxRegime;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;
import br.edu.uniamerica.parceiro_auto.exception.ResourceNotFoundException;
import br.edu.uniamerica.parceiro_auto.repository.BankAccountRepository;
import br.edu.uniamerica.parceiro_auto.repository.CompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.TransactionCategoryRepository;
import br.edu.uniamerica.parceiro_auto.service.FreeBalanceService;
import br.edu.uniamerica.parceiro_auto.service.QuickEntryService;
import br.edu.uniamerica.parceiro_auto.service.ReconciliationService;
import br.edu.uniamerica.parceiro_auto.service.StatementService;
import br.edu.uniamerica.parceiro_auto.service.TaxSettingService;
import br.edu.uniamerica.parceiro_auto.service.TransactionApplicationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

// Cofrinho do imposto, "posso gastar?", conferencia, lancamento de uma linha e extrato
// contra um banco real (H2), passando pela rota normal de criacao de movimentacoes.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ownertools;NON_KEYWORDS=TRANSACTION,VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "spring.jpa.open-in-view=false", "integrations.brasil-api.url=http://127.0.0.1:1"
})
class OwnerToolsIntegrationTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-12-16T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
        }
    }

    @Autowired TransactionApplicationService transactions;
    @Autowired TaxSettingService taxSettings;
    @Autowired FreeBalanceService freeBalance;
    @Autowired ReconciliationService reconciliation;
    @Autowired QuickEntryService quickEntry;
    @Autowired StatementService statement;
    @Autowired CompanyRepository companies;
    @Autowired BankAccountRepository accounts;
    @Autowired TransactionCategoryRepository categories;

    private Company company;
    private Long accountId;
    private Long fuelId;
    private Long salesId;

    @BeforeEach
    void prepareData() {
        company = company(TaxRegime.SIMPLES_NACIONAL);
        accountId = account(company, "Sicoob", "1000.00");
        fuelId = category("Combustível", TransactionType.SAIDA);
        salesId = category("Vendas", TransactionType.ENTRADA);
    }

    @Test
    void taxSettingIsSuggestedByRegimeSavedOnceAndPaidMonthsOnlyMoveForward() {
        assertThat(taxSettings.get(company).configured()).isFalse();
        assertThat(taxSettings.get(company).mode()).isEqualTo(TaxMode.PERCENTUAL);
        assertThat(taxSettings.get(company(TaxRegime.MEI)).mode()).isEqualTo(TaxMode.FIXO);
        assertThatThrownBy(() -> taxSettings.markPaid(company, YearMonth.of(2026, 11)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> taxSettings.save(company, new TaxSettingRequestDTO(TaxMode.PERCENTUAL,
                new BigDecimal("150"), 20))).isInstanceOf(IllegalArgumentException.class);

        taxSettings.save(company, new TaxSettingRequestDTO(TaxMode.PERCENTUAL, new BigDecimal("6.00"), 20));
        var saved = taxSettings.save(company, new TaxSettingRequestDTO(TaxMode.FIXO, new BigDecimal("86.05"), 15));
        taxSettings.markPaid(company, YearMonth.of(2026, 11));
        var paid = taxSettings.markPaid(company, YearMonth.of(2026, 10));

        assertThat(saved.configured()).isTrue();
        assertThat(saved.dueDay()).isEqualTo(15);
        assertThat(paid.paidThrough()).isEqualTo(YearMonth.of(2026, 11));
        assertThat(taxSettings.settingOf(company)).hasValueSatisfying(s -> assertThat(s.mode()).isEqualTo(TaxMode.FIXO));
    }

    @Test
    void freeBalanceSubtractsTheTaxAndAnswersWhetherASpendingFits() {
        create(TransactionType.ENTRADA, "Venda balcao", salesId, "2000.00", "2026-12-03", null);
        create(TransactionType.SAIDA, "Gasolina", fuelId, "100.00", "2026-12-05", null);
        // Recorrencias: entram na previsao (e a mensalidade tambem no imposto dos proximos meses).
        create(TransactionType.ENTRADA, "Mensalidade", salesId, "300.00", "2026-12-10", RecurrenceFrequency.MONTHLY);
        create(TransactionType.SAIDA, "Aluguel", fuelId, "500.00", "2026-12-15", RecurrenceFrequency.MONTHLY);
        taxSettings.save(company, new TaxSettingRequestDTO(TaxMode.PERCENTUAL, new BigDecimal("6.00"), 20));

        var summary = freeBalance.summary(company);

        // 1000 + 2000 - 100 + 300 - 500. Dezembro: 6% de 2300 = 138.
        assertThat(summary.bankBalance()).isEqualByComparingTo("2700.00");
        assertThat(summary.taxReserved()).isEqualByComparingTo("138.00");
        assertThat(summary.freeBalance()).isEqualByComparingTo("2562.00");
        assertThat(summary.taxConfigured()).isTrue();
        // 15/03: 2100 no banco menos 192 de DAS (138 + 3 x 18 das mensalidades previstas).
        assertThat(summary.lowestFreeBalance()).isEqualByComparingTo("1908.00");
        assertThat(summary.lowestFreeDate()).isEqualTo(LocalDate.of(2027, 3, 15));

        var fits = freeBalance.simulate(company, new SpendRequestDTO(new BigDecimal("1800"), TODAY.plusDays(4)));
        var tooMuch = freeBalance.simulate(company, new SpendRequestDTO(new BigDecimal("2000"), TODAY));
        assertThat(fits.fits()).isTrue();
        assertThat(fits.lowestBalance()).isEqualByComparingTo("108.00");
        assertThat(tooMuch.fits()).isFalse();
        assertThat(tooMuch.earliestFitDate()).isNull();

        assertThatThrownBy(() -> freeBalance.simulate(company, new SpendRequestDTO(BigDecimal.TEN, TODAY.minusDays(1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> freeBalance.simulate(company, new SpendRequestDTO(BigDecimal.TEN, TODAY.plusDays(91))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void companyWithoutAccountsHasNoFreeBalanceToSimulate() {
        Company empty = company(TaxRegime.MEI);

        var summary = freeBalance.summary(empty);

        assertThat(summary.bankBalance()).isEqualByComparingTo("0");
        assertThat(summary.taxConfigured()).isFalse();
        assertThat(summary.lowestFreeBalance()).isNull();
        assertThatThrownBy(() -> freeBalance.simulate(empty, new SpendRequestDTO(BigDecimal.TEN, TODAY)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reconcileFindsTheMissingRecurrenceAndTheDuplicateOnlyInThisAccountAndPeriod() {
        Long monthlyId = category("Mensalidades", TransactionType.ENTRADA);
        Long otherAccount = account(company, "Itau", "500.00");
        create(TransactionType.ENTRADA, "Mensalidade", monthlyId, "120.00", "2026-11-01", RecurrenceFrequency.MONTHLY);
        createIn(otherAccount, TransactionType.SAIDA, "Aluguel", fuelId, "120.00", "2026-11-01", RecurrenceFrequency.MONTHLY);
        create(TransactionType.SAIDA, "Gasolina", fuelId, "120.00", "2026-08-01", null);
        create(TransactionType.SAIDA, "Gasolina", fuelId, "120.00", "2026-12-10", null);
        var latest = create(TransactionType.SAIDA, "Gasolina", fuelId, "120.00", "2026-12-10", null);
        BigDecimal system = accounts.findById(accountId).orElseThrow().getBalance();

        var result = reconciliation.reconcile(company, accountId, system.add(new BigDecimal("120.00")));

        assertThat(result.difference()).isEqualByComparingTo("120.00");
        assertThat(result.hints()).extracting(ReconcileHintDTO::kind, ReconcileHintDTO::transactionId)
                .containsExactly(tuple(ReconcileHintDTO.Kind.FALTA_RECORRENCIA, null),
                        tuple(ReconcileHintDTO.Kind.DUPLICADO, latest));
        Long foreign = account(company(TaxRegime.MEI), "Caixa", "0");
        assertThatThrownBy(() -> reconciliation.reconcile(company, foreign, BigDecimal.ONE))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> reconciliation.reconcile(company, -1L, BigDecimal.ONE))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void quickEntryUsesTheHistoryButIgnoresInactiveCategories() {
        Long snacksId = category("Lanches", TransactionType.SAIDA);
        create(TransactionType.SAIDA, "Gasolina posto", fuelId, "100.00", "2026-12-01", null);
        create(TransactionType.SAIDA, "Lanche", snacksId, "15.00", "2026-12-01", null);
        TransactionCategory snacks = categories.findById(snacksId).orElseThrow();
        snacks.setActive(false);
        categories.saveAndFlush(snacks);

        var fuel = quickEntry.parse(company, "gasolina 50 ontem");
        var snack = quickEntry.parse(company, "lanche 12");

        assertThat(fuel.transactionCategoryId()).isEqualTo(fuelId);
        assertThat(fuel.bankAccountId()).isEqualTo(accountId);
        assertThat(fuel.date()).isEqualTo(TODAY.minusDays(1));
        assertThat(snack.missing()).containsExactly("categoria");
    }

    @Test
    void statementMarksWhatIsAlreadyThereAndRejectsUnknownText() {
        create(TransactionType.SAIDA, "Gasolina", fuelId, "120.00", "2026-12-10", null);
        create(TransactionType.SAIDA, "Gasolina", fuelId, "120.00", "2026-11-01", null);
        create(TransactionType.SAIDA, "Gasolina", fuelId, "120.00", "2026-12-20", null);

        var result = statement.match(company, accountId, """
                10/12/2026;PIX POSTO SHELL;-120,00
                12/12/2026;Gasolina;-55,00
                """);

        assertThat(result.read()).isEqualTo(2);
        assertThat(result.found()).isEqualTo(1);
        assertThat(result.items()).extracting(StatementItemDTO::status, StatementItemDTO::transactionCategoryId)
                .containsExactly(tuple(StatementItemDTO.Status.ENCONTRADO, null),
                        tuple(StatementItemDTO.Status.NOVO, fuelId));
        assertThatThrownBy(() -> statement.match(company, accountId, "nada para ler"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private Long create(TransactionType type, String description, Long categoryId, String value, String date,
                        RecurrenceFrequency frequency) {
        return createIn(accountId, type, description, categoryId, value, date, frequency);
    }

    private Long createIn(Long account, TransactionType type, String description, Long categoryId, String value,
                          String date, RecurrenceFrequency frequency) {
        return transactions.create(new TransactionRequestDTO(company.getId(), account, categoryId, type, description,
                new BigDecimal(value), TransactionMethod.PIX, LocalDate.parse(date), frequency, null)).id();
    }

    private Company company(TaxRegime regime) {
        Company newCompany = new Company();
        newCompany.setCnpj(UUID.randomUUID().toString().replace("-", "").substring(0, 14));
        newCompany.setLegalName("Oficina do Ze LTDA");
        newCompany.setTradeName("Oficina do Ze");
        newCompany.setTaxRegime(regime);
        newCompany.setSize(CompanySize.ME);
        newCompany.setLegalNature(LegalNature.LTDA);
        newCompany.setPostalCode("85851-000");
        newCompany.setStreet("Rua");
        newCompany.setStreetNumber("1");
        newCompany.setNeighborhood("Centro");
        newCompany.setCity("Foz do Iguacu");
        newCompany.setState("PR");
        newCompany.setPhone("45999999999");
        newCompany.setEmail("oficina@example.com");
        return companies.saveAndFlush(newCompany);
    }

    private Long account(Company owner, String bank, String balance) {
        BankAccount account = new BankAccount();
        account.setCompany(owner);
        account.setBankName(bank);
        account.setBranch("1234");
        account.setAccountNumber(UUID.randomUUID().toString().substring(0, 8));
        account.setAccountType("CORRENTE");
        account.setDefaultAccount(true);
        account.setBalance(new BigDecimal(balance));
        return accounts.saveAndFlush(account).getId();
    }

    private Long category(String name, TransactionType type) {
        TransactionCategory category = new TransactionCategory();
        category.setCompany(company);
        category.setName(name);
        category.setType(type);
        category.setActive(true);
        return categories.saveAndFlush(category).getId();
    }
}
