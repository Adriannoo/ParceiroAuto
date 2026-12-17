package br.edu.uniamerica.parceiro_auto.controller;

import br.edu.uniamerica.parceiro_auto.controller.dto.ApiResponse;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.AccountDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.CodeDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.EmailChangeDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.EmailOnlyDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.LoginCodeDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.MyInviteDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.NameDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.PasswordChangeDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.PasswordConfirmDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.PasswordResetDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.mapper.UserMapper;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.AuthResponseDTO;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.security.JwtService;
import br.edu.uniamerica.parceiro_auto.service.AccountService;
import br.edu.uniamerica.parceiro_auto.service.EmailDomainChecker;
import br.edu.uniamerica.parceiro_auto.service.MembershipService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// A conta de quem entra: senha nova por codigo, entrar com codigo, "Sua conta" e convites recebidos.
@Tag(name = "Conta")
@RestController
@RequestMapping("api/users")
@RequiredArgsConstructor
public class AccountController {

    private static final String CODE_SENT = "Se o e-mail tiver uma conta confirmada, enviamos um código.";

    private final AccountService accountService;
    private final MembershipService membershipService;
    private final JwtService jwtService;
    private final EmailDomainChecker emailDomainChecker;

    // Sempre 202: a resposta nao diz se o e-mail tem conta.
    @PostMapping("/password-reset")
    @Operation(summary = "Pedir código para criar senha nova")
    @SecurityRequirements
    public ResponseEntity<ApiResponse<Void>> requestPasswordReset(@Valid @RequestBody EmailOnlyDTO dto) {
        accountService.requestPasswordReset(dto.login());
        return ResponseEntity.accepted().body(new ApiResponse<>(CODE_SENT, null));
    }

    @PostMapping("/password-reset/confirm")
    @Operation(summary = "Criar senha nova com o código e entrar")
    @SecurityRequirements
    public ResponseEntity<ApiResponse<AuthResponseDTO>> confirmPasswordReset(@Valid @RequestBody PasswordResetDTO dto) {
        User user = accountService.confirmPasswordReset(dto.login(), dto.code(), dto.newPassword());
        return ResponseEntity.ok(new ApiResponse<>("Senha nova salva!", auth(user)));
    }

    @PostMapping("/login-code")
    @Operation(summary = "Pedir código para entrar sem senha")
    @SecurityRequirements
    public ResponseEntity<ApiResponse<Void>> requestLoginCode(@Valid @RequestBody EmailOnlyDTO dto) {
        accountService.requestLoginCode(dto.login());
        return ResponseEntity.accepted().body(new ApiResponse<>(CODE_SENT, null));
    }

    @PostMapping("/login-code/confirm")
    @Operation(summary = "Entrar com o código do e-mail")
    @SecurityRequirements
    public ResponseEntity<ApiResponse<AuthResponseDTO>> confirmLoginCode(@Valid @RequestBody LoginCodeDTO dto) {
        User user = accountService.confirmLoginCode(dto.login(), dto.code());
        return ResponseEntity.ok(new ApiResponse<>("Login realizado com sucesso!", auth(user)));
    }

    @GetMapping("/me/account")
    @Operation(summary = "Dados da tela Sua conta")
    public ResponseEntity<ApiResponse<AccountDTO>> account(@AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(new ApiResponse<>("Conta", toAccount(accountService.requireUser(userId))));
    }

    @PatchMapping("/me")
    @Operation(summary = "Alterar o nome")
    public ResponseEntity<ApiResponse<AccountDTO>> rename(@AuthenticationPrincipal Long userId, @Valid @RequestBody NameDTO dto) {
        return ResponseEntity.ok(new ApiResponse<>("Nome alterado!", toAccount(accountService.rename(userId, dto.name()))));
    }

    // Devolve um token novo: os tokens antigos (inclusive o deste aparelho) deixam de valer.
    @PostMapping("/me/password")
    @Operation(summary = "Trocar a senha")
    public ResponseEntity<ApiResponse<AuthResponseDTO>> changePassword(@AuthenticationPrincipal Long userId,
                                                                       @Valid @RequestBody PasswordChangeDTO dto) {
        User user = accountService.changePassword(userId, dto.currentPassword(), dto.newPassword());
        return ResponseEntity.ok(new ApiResponse<>("Senha trocada! Os outros aparelhos foram desconectados.", auth(user)));
    }

    @PostMapping("/me/logout-all")
    @Operation(summary = "Sair de todos os aparelhos")
    public ResponseEntity<ApiResponse<AuthResponseDTO>> logoutEverywhere(@AuthenticationPrincipal Long userId) {
        User user = accountService.logoutEverywhere(userId);
        return ResponseEntity.ok(new ApiResponse<>("Os outros aparelhos foram desconectados.", auth(user)));
    }

    @PostMapping("/me/email")
    @Operation(summary = "Pedir troca de e-mail (código no endereço novo)")
    public ResponseEntity<ApiResponse<Void>> requestEmailChange(@AuthenticationPrincipal Long userId,
                                                                @Valid @RequestBody EmailChangeDTO dto) {
        emailDomainChecker.requireReceivesMail(dto.newEmail());
        accountService.requestEmailChange(userId, dto.currentPassword(), dto.newEmail());
        return ResponseEntity.accepted().body(new ApiResponse<>("Enviamos um código para o e-mail novo.", null));
    }

    @PostMapping("/me/email/confirm")
    @Operation(summary = "Confirmar o e-mail novo com o código")
    public ResponseEntity<ApiResponse<AuthResponseDTO>> confirmEmailChange(@AuthenticationPrincipal Long userId,
                                                                           @Valid @RequestBody CodeDTO dto) {
        User user = accountService.confirmEmailChange(userId, dto.code());
        return ResponseEntity.ok(new ApiResponse<>("E-mail trocado!", auth(user)));
    }

    // POST (e nao DELETE) porque leva a senha atual no corpo.
    @PostMapping("/me/delete")
    @Operation(summary = "Excluir a própria conta")
    public ResponseEntity<Void> deleteAccount(@AuthenticationPrincipal Long userId, @Valid @RequestBody PasswordConfirmDTO dto) {
        accountService.deleteAccount(userId, dto.currentPassword());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/invites")
    @Operation(summary = "Convites recebidos")
    public ResponseEntity<ApiResponse<List<MyInviteDTO>>> myInvites() {
        List<MyInviteDTO> invites = membershipService.myInvites().stream()
                .map(i -> new MyInviteDTO(i.getId(), i.getCompany().getId(), i.getCompany().getTradeName(), i.getRole().name(),
                        i.getInvitedBy() == null ? null : i.getInvitedBy().getName(), i.getCreatedAt()))
                .toList();
        return ResponseEntity.ok(new ApiResponse<>("Convites", invites));
    }

    @PostMapping("/me/invites/{id}/accept")
    @Operation(summary = "Aceitar convite")
    public ResponseEntity<ApiResponse<Void>> accept(@PathVariable Long id) {
        membershipService.accept(id);
        return ResponseEntity.ok(new ApiResponse<>("Convite aceito! A empresa já aparece na sua lista.", null));
    }

    @DeleteMapping("/me/invites/{id}")
    @Operation(summary = "Recusar convite")
    public ResponseEntity<Void> decline(@PathVariable Long id) {
        membershipService.decline(id);
        return ResponseEntity.noContent().build();
    }

    private AuthResponseDTO auth(User user) {
        return new AuthResponseDTO(jwtService.generateToken(user), UserMapper.toResponseDTO(user));
    }

    private static AccountDTO toAccount(User user) {
        return new AccountDTO(user.getId(), user.getName(), user.getLogin(), user.getPasswordChangedAt(), user.getLastLoginAt());
    }
}
