package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import java.time.Instant;

public record InviteDTO(Long id, String email, String role, Instant createdAt) {
}
