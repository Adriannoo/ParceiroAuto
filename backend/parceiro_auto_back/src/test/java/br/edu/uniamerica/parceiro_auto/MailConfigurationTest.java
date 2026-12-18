package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.service.mail.LogVerificationMailer;
import br.edu.uniamerica.parceiro_auto.service.mail.SmtpVerificationMailer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

// Configuracao do e-mail na subida: sem remetente, usuario ou senha o modo SMTP nao sobe (antes subia e
// todo codigo "enviado" se perdia). O modo log, so para desenvolver, sobe sem nada disso.
class MailConfigurationTest {

    private final ApplicationContextRunner mailers = new ApplicationContextRunner()
            .withBean(JavaMailSender.class, () -> mock(JavaMailSender.class))
            .withUserConfiguration(SmtpVerificationMailer.class, LogVerificationMailer.class);

    @Test
    void smtpWithEverythingDefinedStartsWithTheRealMailerOnly() {
        mailers.withPropertyValues("app.mail.mode=smtp", "app.mail.from=contato@parceiroauto.com.br",
                        "spring.mail.username=usuario", "spring.mail.password=senha")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(SmtpVerificationMailer.class);
                    assertThat(context).doesNotHaveBean(LogVerificationMailer.class);
                });
    }

    @Test
    void withoutModeTheDefaultIsSmtpAndItRefusesToStartNamingWhatIsMissing() {
        mailers.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("MAIL_FROM, MAIL_USERNAME, MAIL_PASSWORD");
        });
    }

    @Test
    void theMessageNamesOnlyTheMissingVariablesAndNeverShowsAValue() {
        mailers.withPropertyValues("app.mail.mode=smtp", "app.mail.from=contato@parceiroauto.com.br",
                        "spring.mail.username=usuario-secreto", "spring.mail.password=")
                .run(context -> assertThat(context.getStartupFailure()).rootCause()
                        .hasMessageContaining("MAIL_PASSWORD")
                        .hasMessageNotContaining("MAIL_FROM")
                        .hasMessageNotContaining("MAIL_USERNAME")
                        .hasMessageNotContaining("usuario-secreto")
                        .hasMessageNotContaining("contato@parceiroauto.com.br"));
    }

    @Test
    void logModeStartsWithoutAnySmtpVariable() {
        mailers.withPropertyValues("app.mail.mode=log")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(LogVerificationMailer.class);
                    assertThat(context).doesNotHaveBean(SmtpVerificationMailer.class);
                });
    }

    @Test
    void theWholeApplicationDoesNotStartInSmtpModeWithoutTheSender() {
        // Linha de comando vence o application.properties dos testes (que usa o modo log).
        SpringApplicationBuilder app = new SpringApplicationBuilder(ParceiroAutoApplication.class);
        assertThatThrownBy(() -> app.run(
                "--server.port=0",
                "--spring.datasource.url=jdbc:h2:mem:mailconfig;NON_KEYWORDS=TRANSACTION,VALUE;DB_CLOSE_DELAY=-1",
                "--spring.datasource.driver-class-name=org.h2.Driver",
                "--spring.datasource.username=sa", "--spring.datasource.password=",
                "--spring.jpa.hibernate.ddl-auto=create-drop", "--spring.flyway.enabled=false",
                "--app.mail.mode=smtp", "--app.mail.from=",
                "--spring.mail.username=usuario", "--spring.mail.password=senha").close())
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("defina MAIL_FROM no ambiente");
    }
}
