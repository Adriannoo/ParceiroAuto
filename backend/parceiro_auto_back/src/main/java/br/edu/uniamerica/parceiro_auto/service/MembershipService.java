package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.CompanyInvite;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.UserCompany;
import br.edu.uniamerica.parceiro_auto.entity.enums.CodePurpose;
import br.edu.uniamerica.parceiro_auto.entity.enums.UserCompanyRole;
import br.edu.uniamerica.parceiro_auto.exception.BusinessRuleException;
import br.edu.uniamerica.parceiro_auto.exception.ForbiddenException;
import br.edu.uniamerica.parceiro_auto.exception.ResourceNotFoundException;
import br.edu.uniamerica.parceiro_auto.repository.CompanyInviteRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserCompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.mail.MailTemplates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Set;

/**
 * Quem participa de cada empresa: membros, papeis, convites por e-mail e a recuperacao de acesso
 * feita pelo dono. Papeis oferecidos: dono (tudo), edita (lanca e edita) e so consulta.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class MembershipService {

    static final int MAX_PENDING_INVITES = 20;
    static final Set<UserCompanyRole> INVITABLE = Set.of(UserCompanyRole.OWNER, UserCompanyRole.MANAGER, UserCompanyRole.VIEWER);
    static final String LAST_OWNER = "A empresa precisa de pelo menos um dono. Passe a posse para outra pessoa antes.";

    private final CompanyAccessService access;
    private final UserCompanyRepository memberships;
    private final CompanyInviteRepository invites;
    private final UserRepository users;
    private final EmailVerificationService codes;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public record Members(UserCompanyRole myRole, List<UserCompany> members, List<CompanyInvite> invites) {
    }

    // Qualquer membro ve quem participa; os convites pendentes (e-mails de terceiros) so o dono ve.
    @Transactional(readOnly = true)
    public Members list(Long companyId) {
        Company company = access.requireCompany(companyId);
        UserCompanyRole myRole = access.roleIn(companyId);
        List<CompanyInvite> pending = myRole == UserCompanyRole.OWNER ? invites.findByCompanyOrderByCreatedAt(company) : List.of();
        return new Members(myRole, memberships.findByCompanyOrderById(company), pending);
    }

    public CompanyInvite invite(Long companyId, String email, UserCompanyRole role) {
        Company company = access.requireOwner(companyId);
        if (!INVITABLE.contains(role)) {
            throw new IllegalArgumentException("Papel inválido.");
        }
        String target = UserService.normalizeLogin(email);
        User existing = users.findByLogin(target);
        if (existing != null && memberships.existsByCompany_IdAndUser_Id(company.getId(), existing.getId())) {
            throw new BusinessRuleException("Esta pessoa já participa da empresa.");
        }
        if (invites.existsByCompanyAndEmail(company, target)) {
            throw new BusinessRuleException("Já existe um convite para este e-mail.");
        }
        if (invites.countByCompany(company) >= MAX_PENDING_INVITES) {
            throw new BusinessRuleException("Limite de " + MAX_PENDING_INVITES + " convites pendentes. Cancele algum antes.");
        }
        CompanyInvite invite = new CompanyInvite();
        invite.setCompany(company);
        invite.setEmail(target);
        invite.setRole(role);
        invite.setInvitedBy(users.getReferenceById(access.currentUserId()));
        invite.setCreatedAt(clock.instant());
        invites.save(invite);
        events.publishEvent(MailTemplates.invite(target));
        log.info("Convite criado na empresa id:({}) com papel {}", company.getId(), role);
        return invite;
    }

    public void cancelInvite(Long companyId, Long inviteId) {
        Company company = access.requireOwner(companyId);
        invites.delete(invites.findByIdAndCompany(inviteId, company)
                .orElseThrow(() -> new ResourceNotFoundException("Convite nao encontrado")));
    }

    // Convites para o e-mail de quem esta logado (aparecem na tela "Sua conta" e no painel).
    @Transactional(readOnly = true)
    public List<CompanyInvite> myInvites() {
        return invites.findByEmailOrderByCreatedAt(currentUser().getLogin());
    }

    public UserCompany accept(Long inviteId) {
        User me = currentUser();
        CompanyInvite invite = invites.findByIdAndEmail(inviteId, me.getLogin())
                .orElseThrow(() -> new ResourceNotFoundException("Convite nao encontrado"));
        invites.delete(invite);
        return memberships.findByCompany_IdAndUser_Id(invite.getCompany().getId(), me.getId())
                .orElseGet(() -> {
                    UserCompany membership = new UserCompany();
                    membership.setCompany(invite.getCompany());
                    membership.setUser(me);
                    membership.setRole(invite.getRole());
                    log.info("Usuario id:({}) entrou na empresa id:({})", me.getId(), invite.getCompany().getId());
                    return memberships.save(membership);
                });
    }

    public void decline(Long inviteId) {
        User me = currentUser();
        invites.delete(invites.findByIdAndEmail(inviteId, me.getLogin())
                .orElseThrow(() -> new ResourceNotFoundException("Convite nao encontrado")));
    }

    public UserCompany changeRole(Long companyId, Long userId, UserCompanyRole role) {
        Company company = access.requireOwner(companyId);
        if (!INVITABLE.contains(role)) {
            throw new IllegalArgumentException("Papel inválido.");
        }
        UserCompany membership = member(company, userId);
        if (membership.getRole() == UserCompanyRole.OWNER && role != UserCompanyRole.OWNER) {
            requireAnotherOwner(company);
        }
        membership.setRole(role);
        return membership;
    }

    // O dono tira alguem da empresa; qualquer membro pode sair sozinho. A empresa nunca fica sem dono.
    public void remove(Long companyId, Long userId) {
        Long me = access.currentUserId();
        Company company = me.equals(userId) ? access.requireCompany(companyId) : access.requireOwner(companyId);
        UserCompany membership = member(company, userId);
        if (membership.getRole() == UserCompanyRole.OWNER) {
            requireAnotherOwner(company);
        }
        memberships.delete(membership);
    }

    /**
     * Recuperacao pelo dono: o membro perdeu o acesso ao proprio e-mail. O dono informa um endereco novo,
     * que recebe um codigo valido por 24 h; com ele a pessoa cria a senha na tela "Esqueci a senha".
     * So vale se o dono tambem for dono de todas as empresas do membro: assim ninguem ganha, pela
     * recuperacao, acesso a uma empresa que ainda nao controla. O e-mail antigo recebe um aviso.
     */
    public void recoverAccess(Long companyId, Long userId, String newEmail) {
        Company company = access.requireOwner(companyId);
        Long me = access.currentUserId();
        if (me.equals(userId)) {
            throw new IllegalArgumentException("Para a sua própria conta, use \"Esqueci a senha\".");
        }
        UserCompany membership = member(company, userId);
        User target = membership.getUser();
        boolean ownsAllOfThem = memberships.findByUser(target).stream()
                .allMatch(m -> memberships.findByCompany_IdAndUser_Id(m.getCompany().getId(), me)
                        .map(mine -> mine.getRole() == UserCompanyRole.OWNER).orElse(false));
        if (!ownsAllOfThem) {
            throw new ForbiddenException("Esta pessoa também participa de empresas que não são suas. "
                    + "A recuperação precisa ser feita pela própria pessoa.");
        }
        String address = UserService.normalizeLogin(newEmail);
        if (users.findByLogin(address) != null) {
            throw new BusinessRuleException("Este e-mail já é usado por outra conta.");
        }
        if (!codes.requestCode(target, CodePurpose.OWNER_RECOVERY, address)) {
            throw new BusinessRuleException("Já foi enviado um código há pouco. Aguarde um minuto e tente de novo.");
        }
        events.publishEvent(MailTemplates.ownerRecoveryRequested(target.getLogin()));
        log.info("Recuperacao de acesso pedida pelo usuario id:({}) para o usuario id:({})", me, target.getId());
    }

    private UserCompany member(Company company, Long userId) {
        return memberships.findByCompany_IdAndUser_Id(company.getId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Membro nao encontrado"));
    }

    private void requireAnotherOwner(Company company) {
        if (memberships.countByCompanyAndRole(company, UserCompanyRole.OWNER) <= 1) {
            throw new BusinessRuleException(LAST_OWNER);
        }
    }

    private User currentUser() {
        // O filtro do JWT ja confirmou que a conta existe.
        return users.findById(access.currentUserId()).orElseThrow();
    }
}
