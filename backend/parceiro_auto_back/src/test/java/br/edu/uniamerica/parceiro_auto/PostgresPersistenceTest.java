package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.enums.*;
import br.edu.uniamerica.parceiro_auto.repository.*;
import br.edu.uniamerica.parceiro_auto.service.TransactionService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

// Executa somente quando um banco separado de teste for informado pelo terminal.
@EnabledIfSystemProperty(named = "test.postgres.url", matches = ".+")
@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "integrations.brasil-api.url=http://127.0.0.1:1"})
class PostgresPersistenceTest {
    private static final String SCHEMA = "test_" + UUID.randomUUID().toString().replace("-", "");
    @Autowired Flyway flyway;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionService service;
    @Autowired CompanyRepository companies;
    @Autowired BankAccountRepository accounts;
    @Autowired TransactionCategoryRepository categories;
    @Autowired TransactionRepository transactions;
    @Autowired PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("test.postgres.url"));
        registry.add("spring.datasource.username", () -> System.getProperty("test.postgres.user", "postgres"));
        // Aceita a senha por ambiente para nao precisar coloca-la no comando do Maven.
        registry.add("spring.datasource.password", () -> System.getProperty("test.postgres.password",
                System.getenv().getOrDefault("TEST_POSTGRES_PASSWORD", "")));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.datasource.hikari.schema", () -> SCHEMA);
        registry.add("spring.flyway.schemas", () -> SCHEMA);
        registry.add("spring.flyway.default-schema", () -> SCHEMA);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }

    @AfterEach
    void removesOnlyRecordsCreatedByTheseTests() {
        // Preserva a demonstracao da V2 e evita dependencia da ordem dos testes.
        jdbc.update("DELETE FROM transaction WHERE fk_id_company IN (SELECT id FROM company WHERE cnpj IN ('11111111111111', '22222222222222', '33333333333333'))");
        jdbc.update("DELETE FROM bank_account WHERE fk_id_company IN (SELECT id FROM company WHERE cnpj IN ('11111111111111', '22222222222222', '33333333333333'))");
        jdbc.update("DELETE FROM transaction_category WHERE fk_id_company IN (SELECT id FROM company WHERE cnpj IN ('11111111111111', '22222222222222', '33333333333333'))");
        jdbc.update("DELETE FROM company WHERE cnpj IN ('11111111111111', '22222222222222', '33333333333333')");
    }

    @Test
    void migratesEmptySchemaAndDoesNotRepeatMigrations() {
        // Ignora o registro interno de criacao do schema e confere as migrations versionadas.
        assertThat(flyway.info().applied())
                .filteredOn(migration -> migration.getVersion() != null)
                .extracting(migration -> migration.getVersion().toString())
                .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9");
        assertThat(flyway.validateWithResult().validationSuccessful).isTrue();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    @Test
    void v9AccountsInvitesAndCodePurposesFollowTheDatabaseRules() {
        long user = jdbc.queryForObject("INSERT INTO app_user (login, password, name, email_verified) "
                + "VALUES ('v9-teste@example.com', 'x', 'V9', true) RETURNING id", Long.class);
        long company = jdbc.queryForObject("SELECT id FROM company WHERE cnpj = '11222333000181'", Long.class);
        try {
            // Conta nova comeca na versao de sessao 0.
            assertThat(jdbc.queryForObject("SELECT session_version FROM app_user WHERE id = ?", Integer.class, user)).isZero();
            // Finalidade do codigo fora da lista e recusada pelo banco.
            assertThatThrownBy(() -> jdbc.update("INSERT INTO email_verification "
                    + "(fk_id_user, code_hash, expires_at, sent_at, attempts, purpose) "
                    + "VALUES (?, 'h', now(), now(), 0, 'QUALQUER')", user))
                    .isInstanceOf(DataIntegrityViolationException.class);
            // Convite: um por e-mail em cada empresa, papel so entre os oferecidos.
            jdbc.update("INSERT INTO company_invite (fk_id_company, email, role, fk_id_invited_by) "
                    + "VALUES (?, 'convite-v9@example.com', 'VIEWER', ?)", company, user);
            assertThatThrownBy(() -> jdbc.update("INSERT INTO company_invite (fk_id_company, email, role) "
                    + "VALUES (?, 'convite-v9@example.com', 'OWNER')", company))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbc.update("INSERT INTO company_invite (fk_id_company, email, role) "
                    + "VALUES (?, 'outro-v9@example.com', 'ADMIN')", company))
                    .isInstanceOf(DataIntegrityViolationException.class);
            // Excluir a conta mantem o convite, sem quem convidou, e tira o vinculo com a empresa.
            jdbc.update("INSERT INTO user_company (fk_id_company, fk_id_user, role) VALUES (?, ?, 'MANAGER')", company, user);
            jdbc.update("DELETE FROM app_user WHERE id = ?", user);
            assertThat(jdbc.queryForObject("SELECT fk_id_invited_by FROM company_invite "
                    + "WHERE email = 'convite-v9@example.com'", Long.class)).isNull();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM user_company WHERE fk_id_user = ?", Integer.class, user)).isZero();
        } finally {
            jdbc.update("DELETE FROM company_invite WHERE email LIKE '%-v9@example.com'");
            jdbc.update("DELETE FROM app_user WHERE login = 'v9-teste@example.com'");
        }
    }

    @Test
    void v6SeedsBusinessTypesAndAccentsTheOldDefaultCategories() {
        // Oito tipos, cada um com categorias de entrada e de saida.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM business_type WHERE active", Integer.class)).isEqualTo(8);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM business_type t
                WHERE NOT EXISTS (SELECT 1 FROM business_type_category c WHERE c.fk_id_business_type = t.id AND c.type = 'ENTRADA')
                   OR NOT EXISTS (SELECT 1 FROM business_type_category c WHERE c.fk_id_business_type = t.id AND c.type = 'SAIDA')
                """, Integer.class)).isZero();
        assertThat(jdbc.queryForList("""
                SELECT c.name FROM business_type_category c JOIN business_type t ON t.id = c.fk_id_business_type
                WHERE t.code = 'ALIMENTACAO' ORDER BY c.position
                """, String.class)).startsWith("Vendas no salão", "Delivery").contains("Gás");

        // A empresa demonstrativa da V2 tinha as categorias sem acento: a V6 corrige.
        List<String> demo = jdbc.queryForList("""
                SELECT tc.name FROM transaction_category tc JOIN company c ON c.id = tc.fk_id_company
                WHERE c.cnpj = '11222333000181'
                """, String.class);
        assertThat(demo).contains("Serviços", "Peças", "Salários", "Manutenção")
                .doesNotContain("Servicos", "Pecas", "Salarios", "Manutencao");
        // Empresas antigas continuam sem tipo.
        assertThat(jdbc.queryForObject(
                "SELECT fk_id_business_type FROM company WHERE cnpj = '11222333000181'", Long.class)).isNull();
    }

    @Test
    void limitsAndOrdersTransactionsInPostgres() {
        long company = createCompany("11111111111111");
        long account = createAccount(company);
        long category = createCategory(company);
        LocalDate date = LocalDate.of(2026, 9, 18);
        long oldId = createTransaction(company, account, category, date.minusDays(1));
        long firstId = createTransaction(company, account, category, date);
        long lastId = createTransaction(company, account, category, date);

        var result = service.findLastByCompany(companies.findById(company).orElseThrow(), 2);
        assertThat(result).extracting(transaction -> transaction.getId()).containsExactly(lastId, firstId);
        assertThat(result).extracting(transaction -> transaction.getId()).doesNotContain(oldId);
    }

    // Confere no banco que vinculos invalidos nao deixam alteracoes de saldo ou cadastro.
    @Test
    void rejectsForeignRelationsAndPreservesPersistedBalances() {
        long company = createCompany("22222222222222");
        long otherCompany = createCompany("33333333333333");
        long account = createAccount(company);
        long otherAccount = createAccount(otherCompany);
        long category = createCategory(company);
        long otherCategory = createCategory(otherCompany);

        assertThatThrownBy(() -> createTransaction(company, otherAccount, category, LocalDate.now()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> createTransaction(company, account, otherCategory, LocalDate.now()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(balance(account)).isEqualByComparingTo("100.00");
        assertThat(balance(otherAccount)).isEqualByComparingTo("100.00");

        long transactionId = createTransaction(company, account, category, LocalDate.now());
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> tx.execute(status -> service.updateTransaction(
                transactions.findById(transactionId).orElseThrow(),
                accounts.findById(otherAccount).orElseThrow(), categories.findById(category).orElseThrow(),
                TransactionType.ENTRADA, "Teste", BigDecimal.TEN, TransactionMethod.PIX)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(balance(account)).isEqualByComparingTo("110.00");
        assertThat(balance(otherAccount)).isEqualByComparingTo("100.00");
        assertThat(jdbc.queryForObject("SELECT fk_id_bank_account FROM transaction WHERE id = ?", Long.class, transactionId))
                .isEqualTo(account);

        // Uma falha depois da escrita deve desfazer o saldo e a nova movimentacao.
        assertThatThrownBy(() -> tx.execute(status -> {
            createTransaction(company, account, category, LocalDate.now());
            throw new IllegalStateException("Falha simulada para verificar rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(balance(account)).isEqualByComparingTo("110.00");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transaction WHERE fk_id_company = ?", Integer.class, company))
                .isEqualTo(1);
    }

    private long createTransaction(long company, long account, long category, LocalDate date) {
        return new TransactionTemplate(transactionManager).execute(status -> service.createTransaction(
                companies.findById(company).orElseThrow(), accounts.findById(account).orElseThrow(),
                categories.findById(category).orElseThrow(), TransactionType.ENTRADA,
                "Teste", BigDecimal.TEN, TransactionMethod.PIX, date).getId());
    }

    private long createCompany(String cnpj) {
        return jdbc.queryForObject("INSERT INTO company(cnpj, legal_name, trade_name) VALUES (?, 'Teste', 'Teste') RETURNING id", Long.class, cnpj);
    }

    private long createAccount(long company) {
        return jdbc.queryForObject("""
                INSERT INTO bank_account(bank_name, branch, account_number, account_type, balance, default_account, fk_id_company)
                VALUES ('Banco', '1234', '123456', 'CORRENTE', 100, false, ?) RETURNING id
                """, Long.class, company);
    }

    private long createCategory(long company) {
        return jdbc.queryForObject("""
                INSERT INTO transaction_category(name, fk_id_company, type, active)
                VALUES ('Teste', ?, 'ENTRADA', true) RETURNING id
                """, Long.class, company);
    }

    private BigDecimal balance(long account) {
        return jdbc.queryForObject("SELECT balance FROM bank_account WHERE id = ?", BigDecimal.class, account);
    }

    // A instalacao inicial contem um ambiente de demonstracao vinculado ao usuario Gustavo.
    @Test
    void seedsOneDemoWorkspaceForGustavo() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app_user", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT name FROM app_user WHERE login = 'gustavo@empresa.com'", String.class))
                .isEqualTo("Gustavo");
        assertThat(jdbc.queryForObject("SELECT password FROM app_user WHERE login = 'gustavo@empresa.com'", String.class))
                .startsWith("{pbkdf2}");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM company", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_company uc JOIN app_user u ON u.id = uc.fk_id_user WHERE u.login = 'gustavo@empresa.com' AND uc.role = 'OWNER'", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bank_account", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transaction_category", Integer.class)).isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transaction", Integer.class)).isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM recurrence_rule", Integer.class)).isEqualTo(1);
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }
}
