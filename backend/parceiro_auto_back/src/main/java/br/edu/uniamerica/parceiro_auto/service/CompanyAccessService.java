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
