package br.edu.uniamerica.parceiro_auto.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.naming.Context;
import javax.naming.NameNotFoundException;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.util.Hashtable;
import java.util.Locale;
import java.util.regex.Pattern;

// Confere no DNS se o dominio do e-mail recebe mensagens (registro MX, ou A/AAAA na falta dele).
// Barra enderecos inventados como "fulano@asdasd.com" sem biblioteca nova: usa o DNS do proprio Java.
// Se o DNS nao responder (rede fora), o cadastro segue: a confirmacao por codigo fecha essa porta depois.
@Slf4j
@Component
public class EmailDomainChecker {

    public enum Result { RECEIVES_MAIL, NO_MAIL, UNKNOWN }

    // So nomes de dominio comuns chegam ao DNS (nada de esquemas como "ldap://" ou espacos).
    private static final Pattern HOSTNAME = Pattern.compile("^(?=.{1,253}$)([a-z0-9-]{1,63}\\.)+[a-z]{2,63}$");

    private final boolean enabled;

    public EmailDomainChecker(@Value("${app.email.check-domain:true}") boolean enabled) {
        this.enabled = enabled;
    }

    public void requireReceivesMail(String email) {
        if (!enabled || email == null || !email.contains("@")) {
            return;
        }
        String domain = email.substring(email.lastIndexOf('@') + 1).trim().toLowerCase(Locale.ROOT);
        if (!HOSTNAME.matcher(domain).matches() || lookup(domain) == Result.NO_MAIL) {
            throw new IllegalArgumentException(
                    "O domínio " + domain + " não recebe e-mails. Confira o endereço.");
        }
    }

    protected Result lookup(String domain) {
        DirContext context = null;
        try {
            context = openDns();
            // Um tipo por consulta: pedir MX e A juntos falha em dominios grandes (outlook.com).
            Attribute mx = record(context, domain, "MX");
            if (mx != null) {
                return hasRealMailServer(mx) ? Result.RECEIVES_MAIL : Result.NO_MAIL;
            }
            return record(context, domain, "A") != null || record(context, domain, "AAAA") != null
                    ? Result.RECEIVES_MAIL : Result.NO_MAIL;
        } catch (NameNotFoundException e) {
            return Result.NO_MAIL;
        } catch (NamingException e) {
            log.warn("Nao foi possivel consultar o DNS: {}", e.getClass().getSimpleName());
            return Result.UNKNOWN;
        } finally {
            closeQuietly(context);
        }
    }

    // Cliente DNS do proprio Java, com prazo curto para nao segurar o cadastro.
    protected DirContext openDns() throws NamingException {
        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.dns.DnsContextFactory");
        env.put("com.sun.jndi.dns.timeout.initial", "2000");
        env.put("com.sun.jndi.dns.timeout.retries", "1");
        return new InitialDirContext(env);
    }

    private static Attribute record(DirContext context, String domain, String type) throws NamingException {
        Attributes records = context.getAttributes(domain, new String[] {type});
        return records.get(type);
    }

    // "MX 0 ." (RFC 7505) diz que o dominio nao recebe e-mail; dominios estacionados
    // (como asdasd.com) costumam apontar o MX para "localhost", que tambem nao recebe nada.
    private static boolean hasRealMailServer(Attribute mx) throws NamingException {
        NamingEnumeration<?> values = mx.getAll();
        while (values.hasMore()) {
            String[] parts = values.next().toString().trim().split("\\s+");
            String host = parts[parts.length - 1].toLowerCase(Locale.ROOT);
            if (!host.equals(".") && !host.startsWith("localhost")) {
                return true;
            }
        }
        return false;
    }

    private static void closeQuietly(DirContext context) {
        if (context == null) {
            return;
        }
        try {
            context.close();
        } catch (NamingException e) {
            log.debug("Falha ao fechar o contexto DNS", e);
        }
    }
}
