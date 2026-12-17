package br.edu.uniamerica.parceiro_auto.controller;

import br.edu.uniamerica.parceiro_auto.controller.dto.ApiResponse;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.CompanyRoleDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.InviteDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.InviteRequestDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.MemberDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.MembersDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.RecoverAccessDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.account.RoleRequestDTO;
import br.edu.uniamerica.parceiro_auto.entity.CompanyInvite;
import br.edu.uniamerica.parceiro_auto.entity.enums.UserCompanyRole;
import br.edu.uniamerica.parceiro_auto.repository.UserCompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import br.edu.uniamerica.parceiro_auto.service.EmailDomainChecker;
import br.edu.uniamerica.parceiro_auto.service.MembershipService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;

// Quem participa de cada empresa: membros, papeis, convites e recuperacao de acesso pelo dono.
@Tag(name = "Membros da empresa")
@RestController
@RequestMapping("api/companies")
@RequiredArgsConstructor
public class MembershipController {

    private final MembershipService membershipService;
    private final CompanyAccessService companyAccessService;
    private final UserCompanyRepository userCompanyRepository;
    private final UserRepository userRepository;
    private final EmailDomainChecker emailDomainChecker;

    // Papel de quem esta logado em cada empresa dele.
    @GetMapping("/roles")
    @Operation(summary = "Meu papel em cada empresa")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<CompanyRoleDTO>>> myRoles() {
        var me = userRepository.getReferenceById(companyAccessService.currentUserId());
        List<CompanyRoleDTO> roles = userCompanyRepository.findByUser(me).stream()
                .map(m -> new CompanyRoleDTO(m.getCompany().getId(), m.getRole().name()))
                .toList();
        return ResponseEntity.ok(new ApiResponse<>("Papeis", roles));
    }

    @GetMapping("/{companyId}/members")
    @Operation(summary = "Membros e convites da empresa")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<MembersDTO>> members(@PathVariable Long companyId) {
        MembershipService.Members result = membershipService.list(companyId);
        Long me = companyAccessService.currentUserId();
        List<MemberDTO> members = result.members().stream()
                .map(m -> new MemberDTO(m.getUser().getId(), m.getUser().getName(), m.getUser().getLogin(),
                        m.getRole().name(), m.getUser().getId().equals(me)))
                .toList();
        List<InviteDTO> invites = result.invites().stream().map(MembershipController::toInvite).toList();
        return ResponseEntity.ok(new ApiResponse<>("Membros", new MembersDTO(result.myRole().name(), members, invites)));
    }

    @PostMapping("/{companyId}/invites")
    @Operation(summary = "Convidar por e-mail")
    public ResponseEntity<ApiResponse<InviteDTO>> invite(@PathVariable Long companyId, @Valid @RequestBody InviteRequestDTO dto) {
        emailDomainChecker.requireReceivesMail(dto.email());
        CompanyInvite invite = membershipService.invite(companyId, dto.email(), role(dto.role()));
        return ResponseEntity.status(HttpStatus.CREATED).body(new ApiResponse<>("Convite enviado!", toInvite(invite)));
    }

    @DeleteMapping("/{companyId}/invites/{inviteId}")
    @Operation(summary = "Cancelar convite")
    public ResponseEntity<Void> cancelInvite(@PathVariable Long companyId, @PathVariable Long inviteId) {
        membershipService.cancelInvite(companyId, inviteId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{companyId}/members/{userId}")
    @Operation(summary = "Mudar o papel de um membro")
    public ResponseEntity<ApiResponse<Void>> changeRole(@PathVariable Long companyId, @PathVariable Long userId,
                                                        @Valid @RequestBody RoleRequestDTO dto) {
        membershipService.changeRole(companyId, userId, role(dto.role()));
        return ResponseEntity.ok(new ApiResponse<>("Papel alterado!", null));
    }

    // O dono tira alguem; o proprio membro usa a mesma rota para sair da empresa.
    @DeleteMapping("/{companyId}/members/{userId}")
    @Operation(summary = "Remover membro ou sair da empresa")
    public ResponseEntity<Void> remove(@PathVariable Long companyId, @PathVariable Long userId) {
        membershipService.remove(companyId, userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{companyId}/members/{userId}/recover-access")
    @Operation(summary = "Recuperar o acesso de um membro que perdeu o e-mail")
    public ResponseEntity<ApiResponse<Void>> recoverAccess(@PathVariable Long companyId, @PathVariable Long userId,
                                                           @Valid @RequestBody RecoverAccessDTO dto) {
        emailDomainChecker.requireReceivesMail(dto.newEmail());
        membershipService.recoverAccess(companyId, userId, dto.newEmail());
        return ResponseEntity.accepted().body(new ApiResponse<>(
                "Enviamos um código para o e-mail novo. Ele vale por 24 horas.", null));
    }

    private static UserCompanyRole role(String value) {
        try {
            return UserCompanyRole.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Papel inválido.");
        }
    }

    private static InviteDTO toInvite(CompanyInvite invite) {
        return new InviteDTO(invite.getId(), invite.getEmail(), invite.getRole().name(), invite.getCreatedAt());
    }
}
