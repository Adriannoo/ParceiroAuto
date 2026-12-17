package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import java.time.Instant;

// Convite recebido: aparece em "Sua conta" e no painel de quem foi convidado.
public record MyInviteDTO(Long id, Long companyId, String companyName, String role, String invitedBy, Instant createdAt) {
}
