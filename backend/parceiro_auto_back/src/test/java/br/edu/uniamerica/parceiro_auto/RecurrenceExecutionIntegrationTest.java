package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.dto.transaction.TransactionRequestDTO;
import br.edu.uniamerica.parceiro_auto.entity.*;
import br.edu.uniamerica.parceiro_auto.entity.enums.*;
import br.edu.uniamerica.parceiro_auto.repository.*;
import br.edu.uniamerica.parceiro_auto.service.*;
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
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Job de recorrencia contra um banco real (H2), sem transacao envolvendo o teste:
// cada processRule abre e confirma a propria transacao, como em producao.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:recurrence;NON_KEYWORDS=TRANSACTION,VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "spring.jpa.open-in-view=false", "integrations.brasil-api.url=http://127.0.0.1:1"
})
class RecurrenceExecutionIntegrationTest {

    // "Hoje" fixo para o teste nao depender da data em que roda.
    private static final LocalDate CLOCK_TODAY = LocalDate.of(2027, 3, 10);

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2027-03-10T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
        }
    }

    @Autowired TransactionApplicationService applicationService;
    @Autowired RecurrenceExecutionService executionService;
    @Autowired CashForecastService forecastService;
    @Autowired TransactionCategoryService categoryService;
    @Autowired CompanyRepository companies;
    @Autowired BankAccountRepository accounts;
    @Autowired TransactionCategoryRepository categories;
    @Autowired TransactionRepository transactions;
    @Autowired RecurrenceRuleRepository rules;
    @Autowired RecurrenceExecutionRepository executions;
    @Autowired Clock clock;

    private Company company;
    private Long accountId;
    private Long rentCategoryId;

    @BeforeEach
    void prepareData() {
        Company newCompany = new Company();
        newCompany.setCnpj(UUID.randomUUID().toString().replace("-", "").substring(0, 14));
        newCompany.setLegalName("Padaria Sol Nascente LTDA");
        newCompany.setTradeName("Padaria Sol Nascente");
        newCompany.setTaxRegime(TaxRegime.SIMPLES_NACIONAL);
        newCompany.setSize(CompanySize.ME);
        newCompany.setLegalNature(LegalNature.LTDA);
        newCompany.setPostalCode("85851-000");
        newCompany.setStreet("Rua");
        newCompany.setStreetNumber("1");
        newCompany.setNeighborhood("Centro");
        newCompany.setCity("Foz do Iguacu");
        newCompany.setState("PR");
        newCompany.setPhone("45999999999");
        newCompany.setEmail("padaria@example.com");
        company = companies.saveAndFlush(newCompany);

        BankAccount account = new BankAccount();
        account.setCompany(company);
        account.setBankName("Sicoob");
        account.setBranch("1234");
        account.setAccountNumber(UUID.randomUUID().toString().substring(0, 8));
        account.setAccountType("CORRENTE");
        account.setDefaultAccount(true);
        account.setBalance(new BigDecimal("1000.00"));
        accountId = accounts.saveAndFlush(account).getId();

        rentCategoryId = category("Aluguel");
    }

    @Test
    void catchesUpMissedMonthsOnceEvenWhenTheJobRunsTwice() {
        Long ruleId = recurring("Aluguel", rentCategoryId, "100.00", "2027-01-31", RecurrenceFrequency.MONTHLY, null);
        LocalDate today = LocalDate.of(2027, 3, 31);

        int first = executionService.processRule(ruleId, today);
        int second = executionService.processRule(ruleId, today);

        assertThat(first).isEqualTo(2);
        assertThat(second).isZero();
        // 31/01 vira 28/02 e volta para 31/03.
        assertThat(generatedDates(ruleId)).containsExactly(LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31));
        assertBalance("700.00");
        assertThat(rules.findById(ruleId).orElseThrow().getLastExecution()).isEqualTo(today);
        assertThat(forecastService.recentGenerated(company, 60, 5))
                .extracting(item -> item.date())
                .containsExactly(LocalDate.of(2027, 3, 31), LocalDate.of(2027, 2, 28));
    }

    @Test
    void deletedGeneratedTransactionIsNotCreatedAgainEvenIfTheCursorGoesBack() {
        Long ruleId = recurring("Aluguel", rentCategoryId, "100.00", "2027-01-10", RecurrenceFrequency.MONTHLY, null);
        executionService.processRule(ruleId, LocalDate.of(2027, 2, 10));
        Long generatedId = executions.findAll().stream()
                .filter(execution -> execution.getRecurrenceRule().getId().equals(ruleId))
                .findFirst().orElseThrow().getGeneratedTransaction().getId();

        applicationService.delete(generatedId);
        moveCursorBack(ruleId, LocalDate.of(2027, 1, 10));
        int created = executionService.processRule(ruleId, LocalDate.of(2027, 2, 10));

        assertThat(created).isZero();
        assertThat(transactions.findById(generatedId)).isEmpty();
        assertThat(generatedDates(ruleId)).containsExactly(LocalDate.of(2027, 2, 10));
        assertBalance("900.00");
    }

    @Test
    void editingTheOriginalTransactionKeepsTheCursor() {
        Long ruleId = recurring("Aluguel", rentCategoryId, "100.00", "2027-01-10", RecurrenceFrequency.MONTHLY, null);
        executionService.processRule(ruleId, LocalDate.of(2027, 3, 10));
        Long templateId = rules.findById(ruleId).orElseThrow().getTransaction().getId();

        applicationService.update(templateId, request("Aluguel reajustado", rentCategoryId, "120.00",
                "2027-01-10", RecurrenceFrequency.MONTHLY, null));

        assertThat(rules.findById(ruleId).orElseThrow().getLastExecution()).isEqualTo(LocalDate.of(2027, 3, 10));
        assertThat(executionService.processRule(ruleId, LocalDate.of(2027, 3, 10))).isZero();
    }

    @Test
    void stopsAtTheEndDate() {
        Long ruleId = recurring("Aluguel", rentCategoryId, "100.00", "2027-01-10", RecurrenceFrequency.MONTHLY,
                "2027-02-20");

        executionService.processRule(ruleId, LocalDate.of(2027, 6, 1));

        assertThat(generatedDates(ruleId)).containsExactly(LocalDate.of(2027, 2, 10));
        assertThat(executionService.findDueRuleIds(LocalDate.of(2027, 7, 1))).doesNotContain(ruleId);
    }

    @Test
    void longBacklogIsSplitAtTheLimitAndContinuesInTheNextRun() {
        Long ruleId = recurring("Pao de queijo", rentCategoryId, "1.00", "2025-01-01", RecurrenceFrequency.DAILY,
                null);

        int first = executionService.processRule(ruleId, LocalDate.of(2027, 3, 10));

        assertThat(first).isEqualTo(366);
        assertThat(rules.findById(ruleId).orElseThrow().getLastExecution()).isEqualTo(LocalDate.of(2026, 1, 2));
        assertThat(executionService.findDueRuleIds(LocalDate.of(2027, 3, 10))).contains(ruleId);
        assertThat(executionService.processRule(ruleId, LocalDate.of(2027, 3, 10))).isEqualTo(366);
    }

    @Test
    void ruleThatFailsDoesNotStopTheOthersAndKeepsItsCursor() {
        Long brokenCategoryId = category("Internet");
        Long brokenRuleId = recurring("Internet", brokenCategoryId, "50.00", "2027-02-01", RecurrenceFrequency.MONTHLY,
                null);
        Long okRuleId = recurring("Aluguel", rentCategoryId, "100.00", "2027-02-01", RecurrenceFrequency.MONTHLY, null);
        categoryService.deactivateCategory(company, brokenCategoryId);

        int created = new RecurrenceScheduler(executionService, clock).runDueRules();

        assertThat(created).isGreaterThanOrEqualTo(1);
        assertThat(generatedDates(okRuleId)).containsExactly(LocalDate.of(2027, 3, 1));
        assertThat(generatedDates(brokenRuleId)).isEmpty();
        assertThat(rules.findById(brokenRuleId).orElseThrow().getLastExecution()).isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(rules.findById(okRuleId).orElseThrow().getLastExecution()).isEqualTo(CLOCK_TODAY);
        // A previsao enxerga a regra parada como pendente: entra hoje.
        var forecast = forecastService.forecast(company, 30).getFirst();
        assertThat(forecast.movements()).extracting(movement -> movement.date()).contains(CLOCK_TODAY);
    }

    @Test
    void unknownRuleIsIgnored() {
        assertThat(executionService.processRule(Long.MAX_VALUE, CLOCK_TODAY)).isZero();
    }

    private Long category(String name) {
        TransactionCategory category = new TransactionCategory();
        category.setCompany(company);
        category.setName(name);
        category.setType(TransactionType.SAIDA);
        category.setActive(true);
        return categories.saveAndFlush(category).getId();
    }

    private Long recurring(String description, Long categoryId, String value, String date,
                           RecurrenceFrequency frequency, String endDate) {
        var created = applicationService.create(request(description, categoryId, value, date, frequency, endDate));
        return rules.findAll().stream()
                .filter(rule -> rule.getTransaction().getId().equals(created.id()))
                .findFirst().orElseThrow().getId();
    }

    private TransactionRequestDTO request(String description, Long categoryId, String value, String date,
                                          RecurrenceFrequency frequency, String endDate) {
        return new TransactionRequestDTO(company.getId(), accountId, categoryId, TransactionType.SAIDA, description,
                new BigDecimal(value), TransactionMethod.PIX, LocalDate.parse(date), frequency,
                endDate == null ? null : LocalDate.parse(endDate));
    }

    private void moveCursorBack(Long ruleId, LocalDate date) {
        RecurrenceRule rule = rules.findById(ruleId).orElseThrow();
        rule.setLastExecution(date);
        rules.saveAndFlush(rule);
    }

    private List<LocalDate> generatedDates(Long ruleId) {
        return executions.findAll().stream()
                .filter(execution -> execution.getRecurrenceRule().getId().equals(ruleId))
                .map(RecurrenceExecution::getOccurrenceDate)
                .sorted()
                .toList();
    }

    private void assertBalance(String expected) {
        assertThat(accounts.findById(accountId).orElseThrow().getBalance()).isEqualByComparingTo(expected);
    }
}
