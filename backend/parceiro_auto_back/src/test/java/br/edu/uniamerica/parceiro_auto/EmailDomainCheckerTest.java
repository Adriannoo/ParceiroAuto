package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.service.EmailDomainChecker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// A regra do cadastro sem depender da rede: o DNS e trocado por uma resposta fixa.
class EmailDomainCheckerTest {

    @Test
    void refusesDomainWithoutMailAndNamesItInTheMessage() {
        var checker = answering(EmailDomainChecker.Result.NO_MAIL);

        assertThatThrownBy(() -> checker.requireReceivesMail("Fulano@ASDASD.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("O domínio asdasd.com não recebe e-mails. Confira o endereço.");
        assertThat(checker.asked).containsExactly("asdasd.com");
    }

    @Test
    void acceptsDomainThatReceivesMailOrWhenDnsIsUnavailable() {
        assertThatCode(() -> answering(EmailDomainChecker.Result.RECEIVES_MAIL).requireReceivesMail("ana@gmail.com"))
                .doesNotThrowAnyException();
        assertThatCode(() -> answering(EmailDomainChecker.Result.UNKNOWN).requireReceivesMail("ana@empresa.com.br"))
                .doesNotThrowAnyException();
    }

    @Test
    void turnedOffDoesNotTouchDns() {
        var checker = new FixedChecker(false, EmailDomainChecker.Result.NO_MAIL);

        checker.requireReceivesMail("fulano@asdasd.com");

        assertThat(checker.asked).isEmpty();
    }

    private static FixedChecker answering(EmailDomainChecker.Result result) {
        return new FixedChecker(true, result);
    }

    private static class FixedChecker extends EmailDomainChecker {
        private final Result result;
        private final List<String> asked = new ArrayList<>();

        FixedChecker(boolean enabled, Result result) {
            super(enabled);
            this.result = result;
        }

        @Override
        protected Result lookup(String domain) {
            asked.add(domain);
            return result;
        }
    }
}
