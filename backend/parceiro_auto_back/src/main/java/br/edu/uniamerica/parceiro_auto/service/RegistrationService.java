package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Cadastro completo: cria a conta sem confirmacao e gera o codigo na mesma transacao.
// O e-mail sai depois do commit, em segundo plano.
@Service
@RequiredArgsConstructor
public class RegistrationService {

    private final UserService userService;
    private final EmailVerificationService emailVerificationService;

    @Transactional
    public User register(String login, String password, String name) {
        User user = userService.createUser(login, password, name);
        emailVerificationService.start(user);
        return user;
    }
}
