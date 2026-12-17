package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import java.time.Instant;

// Dados da tela "Sua conta".
public record AccountDTO(Long id, String name, String login, Instant passwordChangedAt, Instant lastLoginAt) {
}
