package br.edu.uniamerica.parceiro_auto.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

// Relogio unico da aplicacao no fuso do negocio. Nos testes ele e trocado por um
// relogio fixo, para que "hoje" nao dependa da data em que o teste roda.
@Configuration
public class ClockConfig {

    public static final String ZONE = "America/Sao_Paulo";

    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of(ZONE));
    }
}
