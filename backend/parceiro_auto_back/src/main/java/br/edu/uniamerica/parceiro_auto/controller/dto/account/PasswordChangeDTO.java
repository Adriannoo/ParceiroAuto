package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Troca de senha de quem esta logado: pede a senha atual.
public record PasswordChangeDTO(
        @NotBlank(message = "Informe a senha atual.") String currentPassword,
        @NotBlank(message = "Informe a senha nova.")
        @Size(min = 8, max = 100, message = "A senha deve ter entre 8 e 100 caracteres.")
        @Pattern(regexp = "^(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).+$",
                message = "A senha precisa de uma letra maiúscula, um número e um símbolo.")
        String newPassword
) {
}
