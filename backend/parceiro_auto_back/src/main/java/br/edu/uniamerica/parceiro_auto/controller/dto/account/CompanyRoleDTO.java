package br.edu.uniamerica.parceiro_auto.controller.dto.account;

// Papel de quem esta logado em cada empresa, para o front esconder o que a pessoa nao pode fazer.
public record CompanyRoleDTO(Long companyId, String role) {
}
