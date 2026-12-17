package br.edu.uniamerica.parceiro_auto.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

// Liga o @Async: o e-mail do codigo sai numa thread separada, sem segurar a resposta do cadastro.
@Configuration
@EnableAsync
public class AsyncConfig {
}
