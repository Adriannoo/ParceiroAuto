package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.UserCompany;
import br.edu.uniamerica.parceiro_auto.entity.enums.UserCompanyRole;
import br.edu.uniamerica.parceiro_auto.exception.ForbiddenException;
import br.edu.uniamerica.parceiro_auto.exception.ResourceNotFoundException;
import br.edu.uniamerica.parceiro_auto.repository.CompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserCompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

// Garante que o usuario logado so acesse as empresas (e os dados delas) que sao dele.
@Service
@RequiredArgsConstructor
public class CompanyAccessService {
    static final String FORBIDDEN_MESSAGE = "Voce nao tem permissao para acessar esta empresa";
    static final String NOT_FOUND_MESSAGE = "Empresa nao encontrada";
    static final String READ_ONLY_MESSAGE = "Seu acesso a esta empresa é só para consulta. Peça ao dono para mudar o seu papel.";
    static final String OWNER_ONLY_MESSAGE = "Só o dono da empresa pode fazer isso.";

    private final CompanyRepository companyRepository;
    private final UserCompanyRepository userCompanyRepository;
    private final UserRepository userRepository;

    // Id do usuario dono do token. O JwtAuthenticationFilter coloca esse id no SecurityContext.
    public Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Long id)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario nao autenticado");
        }
        return id;
    }

    public Company requireCompany(Long companyId) {
        Long userId = currentUserId();
        return companyRepository.findByIdAndUserCompanies_User_Id(companyId, userId)
                .orElseThrow(() -> notFoundOrForbidden(companyId));
    }

    public void requireAccess(Company company) {
        if (company == null || company.getId() == null) {
            throw new ResourceNotFoundException(NOT_FOUND_MESSAGE);
        }
        // A empresa veio do banco, entao ela existe: se nao e do usuario, e falta de permissao.
        if (!userCompanyRepository.existsByCompany_IdAndUser_Id(company.getId(), currentUserId())) {
            throw new ForbiddenException(FORBIDDEN_MESSAGE);
        }
    }

    public void requireAccess(Long companyId) {
        if (!userCompanyRepository.existsByCompany_IdAndUser_Id(companyId, currentUserId())) {
            throw notFoundOrForbidden(companyId);
        }
    }

    // Papel do usuario logado na empresa (a empresa precisa ser dele).
    public UserCompanyRole roleIn(Long companyId) {
        return userCompanyRepository.findByCompany_IdAndUser_Id(companyId, currentUserId())
                .map(UserCompany::getRole)
                .orElseThrow(() -> notFoundOrForbidden(companyId));
    }

    // Lancar, editar e excluir dados da empresa: dono ou quem edita. Quem so consulta recebe 403.
    public Company requireEditor(Long companyId) {
        Company company = requireCompany(companyId);
        requireEditorRole(company.getId());
        return company;
    }

    public void requireEditor(Company company) {
        requireAccess(company);
        requireEditorRole(company.getId());
    }

    public void requireEditorAccess(Long companyId) {
        requireAccess(companyId);
        requireEditorRole(companyId);
    }

    // Cadastro da empresa, membros, convites e exclusao: so o dono.
    public Company requireOwner(Long companyId) {
        Company company = requireCompany(companyId);
        if (roleIn(company.getId()) != UserCompanyRole.OWNER) {
            throw new ForbiddenException(OWNER_ONLY_MESSAGE);
        }
        return company;
    }

    public static boolean canEdit(UserCompanyRole role) {
        return role != UserCompanyRole.VIEWER;
    }

    private void requireEditorRole(Long companyId) {
        if (!canEdit(roleIn(companyId))) {
            throw new ForbiddenException(READ_ONLY_MESSAGE);
        }
    }

    public void linkOwner(Company company, Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario nao encontrado"));
        UserCompany membership = new UserCompany();
        membership.setCompany(company);
        membership.setUser(user);
        membership.setRole(UserCompanyRole.OWNER);
        userCompanyRepository.save(membership);
    }

    // 404 quando a empresa nao existe; 403 quando existe mas pertence a outro usuario.
    private RuntimeException notFoundOrForbidden(Long companyId) {
        if (companyId != null && companyRepository.existsById(companyId)) {
            return new ForbiddenException(FORBIDDEN_MESSAGE);
        }
        return new ResourceNotFoundException(NOT_FOUND_MESSAGE);
    }
}
