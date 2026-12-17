package br.edu.uniamerica.parceiro_auto.controller.dto.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserRegistrationDTO(
    @NotBlank(message = "Informe o e-mail.")
    @Size(max = 50, message = "O e-mail deve ter no máximo 50 caracteres.")
    @Email(regexp = "^[^\\s@]+@[^\\s@]+\\.[A-Za-z]{2,}$", message = "Informe um e-mail válido, como nome@empresa.com.br.")
    String login,

    @NotBlank(message = "Informe a senha.")
    @Size(min = 8, max = 100, message = "A senha deve ter entre 8 e 100 caracteres.")
    @Pattern(regexp = "^(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).+$",
            message = "A senha precisa de uma letra maiúscula, um número e um símbolo.")
    String password,

    @Size(max = 100) String name
) {}
