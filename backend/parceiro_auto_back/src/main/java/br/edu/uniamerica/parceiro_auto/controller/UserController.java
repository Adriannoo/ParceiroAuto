package br.edu.uniamerica.parceiro_auto.controller;

import br.edu.uniamerica.parceiro_auto.controller.dto.ApiResponse;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.AuthResponseDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.UserRequestDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.UserResponseDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.mapper.UserMapper;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.security.JwtService;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.EmailCodeDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.EmailResendDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.VerificationPendingDTO;
import br.edu.uniamerica.parceiro_auto.exception.EmailNotVerifiedException;
import br.edu.uniamerica.parceiro_auto.service.AccountService;
import br.edu.uniamerica.parceiro_auto.service.EmailDomainChecker;
import br.edu.uniamerica.parceiro_auto.service.EmailVerificationService;
import br.edu.uniamerica.parceiro_auto.service.RegistrationService;
import br.edu.uniamerica.parceiro_auto.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.UserRegistrationDTO;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Tag(name = "Usuários")
@RestController
@RequestMapping("api/users")
public class UserController {
    private final UserService userService;
    private final JwtService jwtService;
    private final EmailDomainChecker emailDomainChecker;
    private final RegistrationService registrationService;
    private final EmailVerificationService emailVerificationService;
    private final AccountService accountService;

    public UserController(UserService userService, JwtService jwtService, EmailDomainChecker emailDomainChecker,
                          RegistrationService registrationService, EmailVerificationService emailVerificationService,
                          AccountService accountService) {
        this.userService = userService;
        this.jwtService = jwtService;
        this.emailDomainChecker = emailDomainChecker;
        this.registrationService = registrationService;
        this.emailVerificationService = emailVerificationService;
        this.accountService = accountService;
    }

    // Endpoint para criar um novo usuario
    // Devolve 201 CREATED sem token: a conta so entra depois de confirmar o codigo enviado por e-mail.
    // POST localhost:8080/api/users
    @PostMapping
    @Operation(summary = "Cadastrar usuário")
    @SecurityRequirements // rota publica: no Swagger aparece sem cadeado
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Criado com sucesso", useReturnTypeSchema = true)
    public ResponseEntity<ApiResponse<VerificationPendingDTO>> create(@Valid @RequestBody UserRegistrationDTO dto) {
        emailDomainChecker.requireReceivesMail(dto.login());
        User user = registrationService.register(dto.login(), dto.password(), dto.name());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>("Enviamos um código para o seu e-mail.",
                        new VerificationPendingDTO(user.getLogin(), EmailVerificationService.VALID_MINUTES)));
    }

    // Confirma o e-mail com o codigo e ja entra no sistema (devolve o token).
    // POST localhost:8080/api/users/verify-email
    @PostMapping("/verify-email")
    @Operation(summary = "Confirmar e-mail com o código")
    @SecurityRequirements
    public ResponseEntity<ApiResponse<AuthResponseDTO>> verifyEmail(@Valid @RequestBody EmailCodeDTO dto) {
        User user = emailVerificationService.confirm(dto.login(), dto.code());
        return ResponseEntity.ok(new ApiResponse<>("E-mail confirmado!", authResponse(user)));
    }

    // Reenvia o codigo. Sempre 202, exista a conta ou nao, para nao revelar e-mails cadastrados.
    // POST localhost:8080/api/users/verify-email/resend
    @PostMapping("/verify-email/resend")
    @Operation(summary = "Reenviar o código de confirmação")
    @SecurityRequirements
    public ResponseEntity<ApiResponse<Void>> resendCode(@Valid @RequestBody EmailResendDTO dto) {
        emailVerificationService.resend(dto.login());
        return ResponseEntity.accepted()
                .body(new ApiResponse<>("Se o e-mail estiver aguardando confirmação, um novo código foi enviado.", null));
    }

    // Endpoint para autenticar um usuario
    // Devolve 200 OK com o token JWT; login ou senha errados devolvem 401.
    // POST localhost:8080/api/users/login
    @PostMapping("/login")
    @Operation(summary = "Autenticar usuário")
    @SecurityRequirements // rota publica: no Swagger aparece sem cadeado
    public ResponseEntity<ApiResponse<AuthResponseDTO>> authenticate(@Valid @RequestBody UserRequestDTO dto) {
        User user = userService.authenticate(dto.login(), dto.password());

        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login ou senha invalidos!");
        }
        if (!user.isEmailVerified()) {
            // Senha certa, e-mail pendente: manda um codigo novo (respeitando o intervalo) e avisa o front.
            emailVerificationService.resend(user.getLogin());
            throw new EmailNotVerifiedException();
        }

        // Registra a hora do login e cancela uma recuperacao pelo dono pendente (a pessoa ainda tem acesso).
        return ResponseEntity.ok(new ApiResponse<>("Login realizado com sucesso!",
                authResponse(accountService.recordLogin(user.getId()))));
    }

    private AuthResponseDTO authResponse(User user) {
        return new AuthResponseDTO(jwtService.generateToken(user), UserMapper.toResponseDTO(user));
    }

    // Usuario dono do token. O front chama depois de um F5 para recarregar o nome.
    // O logout e feito so no front (apaga o token), porque o servidor nao guarda sessao.
    // GET localhost:8080/api/users/me
    @GetMapping("/me")
    @Operation(summary = "Usuário autenticado")
    public ResponseEntity<ApiResponse<UserResponseDTO>> currentUser(@AuthenticationPrincipal Long userId) {
        var user = userService.findById(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sessao expirada. Entre novamente."));
        return ResponseEntity.ok(new ApiResponse<>("Usuario autenticado", UserMapper.toResponseDTO(user)));
    }
}
