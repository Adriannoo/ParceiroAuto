package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.service.EmailDomainChecker;
import org.junit.jupiter.api.Test;

import javax.naming.NameNotFoundException;
import javax.naming.NamingException;
import javax.naming.directory.BasicAttribute;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.DirContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

// Leitura das respostas do DNS (MX, A, AAAA) com um DNS falso: sem rede no teste.
class EmailDomainDnsTest {

    private final DirContext dns = mock(DirContext.class);
    private final EmailDomainChecker checker = new EmailDomainChecker(true) {
        @Override
        protected DirContext openDns() {
            return dns;
        }
    };

    @Test
    void realMailServerIsAccepted() throws Exception {
        answer("MX", "10 aspmx.l.google.com.");

        assertThatCode(() -> checker.requireReceivesMail("ana@empresa.com.br")).doesNotThrowAnyException();
        verify(dns).close();
    }

    @Test
    void nullMxOrLocalhostMxMeansNoMail() throws Exception {
        answer("MX", "0 .");
        assertRefused("ana@semcorreio.com");

        answer("MX", "10 localhost.");
        assertRefused("ana@estacionado.com");
    }

    @Test
    void withoutMxTheAddressRecordDecides() throws Exception {
        answer("MX", null);
        answer("A", null);
        answer("AAAA", "2001:db8::1");
        assertThatCode(() -> checker.requireReceivesMail("ana@so-ipv6.com")).doesNotThrowAnyException();

        answer("AAAA", null);
        assertRefused("ana@sem-registro.com");
    }

    @Test
    void unknownDomainIsRefusedButDnsOutageLetsTheRegistrationGoOn() throws Exception {
        when(dns.getAttributes(eq("inexistente.com"), any(String[].class))).thenThrow(new NameNotFoundException());
        assertRefused("ana@inexistente.com");

        when(dns.getAttributes(eq("fora.com"), any(String[].class))).thenThrow(new NamingException("timeout"));
        doThrow(new NamingException("close")).when(dns).close();
        assertThatCode(() -> checker.requireReceivesMail("ana@fora.com")).doesNotThrowAnyException();
    }

    @Test
    void domainThatIsNotAHostnameNeverReachesTheDns() throws Exception {
        assertRefused("ana@ldap://x/y.com");
        assertRefused("ana@sem-ponto");
        verify(dns, never()).getAttributes(any(String.class), any(String[].class));
    }

    @Test
    void ignoresEmptyOrMalformedInput() {
        assertThatCode(() -> checker.requireReceivesMail(null)).doesNotThrowAnyException();
        assertThatCode(() -> checker.requireReceivesMail("sem-arroba")).doesNotThrowAnyException();
        verifyNoInteractions(dns);
    }

    @Test
    void realDnsClientUsesShortTimeoutsSoTheRegistrationIsNotHeld() throws Exception {
        // Criar o cliente nao consulta a rede: so confere a configuracao.
        DirContext real = new EmailDomainChecker(true) {
            DirContext open() throws NamingException {
                return openDns();
            }
        }.open();
        try {
            assertThat(real.getEnvironment().get("com.sun.jndi.dns.timeout.initial")).isEqualTo("2000");
            assertThat(real.getEnvironment().get("com.sun.jndi.dns.timeout.retries")).isEqualTo("1");
        } finally {
            real.close();
        }
    }

    private void answer(String type, String value) throws NamingException {
        BasicAttributes attributes = new BasicAttributes();
        if (value != null) {
            attributes.put(new BasicAttribute(type, value));
        }
        when(dns.getAttributes(any(String.class), eq(new String[] {type}))).thenReturn(attributes);
    }

    private void assertRefused(String email) {
        assertThatThrownBy(() -> checker.requireReceivesMail(email))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("não recebe e-mails");
    }
}
