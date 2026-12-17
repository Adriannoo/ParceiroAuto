package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Cadastro completo: cria a conta sem confirmacao e gera o codigo na mesma transacao.
// O e-mail sai depois do commit, em segundo plano.
// Se o e-mail ja tem uma conta que nunca foi confirmada e passou de 24 h, o cadastro novo a assume
// (senha e nome novos, codigo novo). Antes disso continua 409: assim ninguem troca a senha de uma
// conta que o dono do e-mail acabou de criar e ainda vai confirmar.
@Service
@RequiredArgsConstructor
public class RegistrationService {

    private final UserService userService;
    private final EmailVerificationService emailVerificationService;

    @Transactional
    public User register(String login, String password, String name) {
        User pending = userService.findByLogin(login);
        if (pending != null && !pending.isEmailVerified() && emailVerificationService.isReplaceable(pending)) {
            userService.replacePendingCredentials(pending, password, name);
            emailVerificationService.restartPending(pending);
            return pending;
        }
        User user = userService.createUser(login, password, name);
        emailVerificationService.start(user);
        return user;
    }
}
