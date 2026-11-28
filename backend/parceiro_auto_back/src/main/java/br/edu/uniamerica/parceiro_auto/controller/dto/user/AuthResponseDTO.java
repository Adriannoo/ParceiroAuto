package br.edu.uniamerica.parceiro_auto.controller.dto.user;

// Resposta do login e do cadastro: o token JWT e os dados publicos do usuario (sem a senha).
public record AuthResponseDTO(
        String token,
        UserResponseDTO user
) {
}
