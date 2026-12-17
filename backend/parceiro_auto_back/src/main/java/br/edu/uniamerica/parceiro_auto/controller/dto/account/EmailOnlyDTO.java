package br.edu.uniamerica.parceiro_auto.controller.dto.account;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Pedido publico de codigo (senha nova ou entrar sem senha).
public record EmailOnlyDTO(
        @NotBlank(message = "Informe o e-mail.")
        @Size(max = 50, message = "O e-mail deve ter no máximo 50 caracteres.")
        @Email(regexp = "^[^\\s@]+@[^\\s@]+\\.[A-Za-z]{2,}$", message = "Informe um e-mail válido, como nome@empresa.com.br.")
        String login
) {
}
