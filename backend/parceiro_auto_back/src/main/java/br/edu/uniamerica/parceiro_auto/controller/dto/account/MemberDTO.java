package br.edu.uniamerica.parceiro_auto.controller.dto.account;

public record MemberDTO(Long userId, String name, String email, String role, boolean you) {
}
