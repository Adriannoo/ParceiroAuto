package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.UserCompany;
import br.edu.uniamerica.parceiro_auto.entity.enums.UserCompanyRole;
import br.edu.uniamerica.parceiro_auto.exception.ForbiddenException;
import br.edu.uniamerica.parceiro_auto.exception.ResourceNotFoundException;
import br.edu.uniamerica.parceiro_auto.repository.CompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserCompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class CompanyAccessServiceTest {

    private static final Long USER_ID = 42L;
    private static final Long COMPANY_ID = 7L;

    private final CompanyRepository companyRepository = mock(CompanyRepository.class);
    private final UserCompanyRepository userCompanyRepository = mock(UserCompanyRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final CompanyAccessService service = new CompanyAccessService(
            companyRepository,
            userCompanyRepository,
            userRepository
    );

    // Simula o que o JwtAuthenticationFilter faz quando recebe um token valido.
    @BeforeEach
    void setUp() {
        authenticateAs(USER_ID);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsCompanyWhenItBelongsToCurrentUser() {
        // Arrange
        Company company = new Company();
        company.setId(COMPANY_ID);
        when(companyRepository.findByIdAndUserCompanies_User_Id(COMPANY_ID, USER_ID))
                .thenReturn(Optional.of(company));

        // Act
        Company result = service.requireCompany(COMPANY_ID);

        // Assert
        assertThat(result).isSameAs(company);
        verify(companyRepository).findByIdAndUserCompanies_User_Id(COMPANY_ID, USER_ID);
        verifyNoInteractions(userCompanyRepository, userRepository);
    }

    @Test
    void rejectsWith403CompanyThatBelongsToAnotherUser() {
        // Arrange
        when(companyRepository.findByIdAndUserCompanies_User_Id(COMPANY_ID, USER_ID))
                .thenReturn(Optional.empty());
        when(companyRepository.existsById(COMPANY_ID)).thenReturn(true);

        // Act & Assert
        assertThatThrownBy(() -> service.requireCompany(COMPANY_ID))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Voce nao tem permissao para acessar esta empresa");
        verifyNoInteractions(userCompanyRepository, userRepository);
    }

    @Test
    void rejectsWith404CompanyThatDoesNotExist() {
        // Arrange
        when(companyRepository.findByIdAndUserCompanies_User_Id(COMPANY_ID, USER_ID))
                .thenReturn(Optional.empty());
        when(companyRepository.existsById(COMPANY_ID)).thenReturn(false);

        // Act & Assert
        assertThatThrownBy(() -> service.requireCompany(COMPANY_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Empresa nao encontrada");
    }

    @Test
    void rejectsWith404WhenCompanyIdIsNull() {
        // Act & Assert
        assertThatThrownBy(() -> service.requireCompany(null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Empresa nao encontrada");
        verify(companyRepository, never()).existsById(any());
    }

    @Test
    void rejectsRequestWithoutAuthenticatedUserBeforeQueryingCompanies() {
        // Arrange
        SecurityContextHolder.clearContext();

        // Act & Assert
        assertThatThrownBy(() -> service.requireCompany(COMPANY_ID))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(401));
        verifyNoInteractions(companyRepository, userCompanyRepository, userRepository);
    }

    @Test
    void returnsCurrentUserIdFromSecurityContext() {
        // Act
        Long result = service.currentUserId();

        // Assert
        assertThat(result).isEqualTo(USER_ID);
        verifyNoInteractions(companyRepository, userCompanyRepository, userRepository);
    }

    @Test
    void rejectsAuthenticationWhosePrincipalIsNotAUserId() {
        // Arrange: um principal que nao veio do nosso filtro JWT (ex.: texto).
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("42", null, List.of()));

        // Act & Assert
        assertThatThrownBy(service::currentUserId)
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(401));
    }

    @Test
    void allowsAccessWhenCompanyIsLinkedToUser() {
        // Arrange
        when(userCompanyRepository.existsByCompany_IdAndUser_Id(COMPANY_ID, USER_ID)).thenReturn(true);

        // Act
        service.requireAccess(COMPANY_ID);

        // Assert
        verify(userCompanyRepository).existsByCompany_IdAndUser_Id(COMPANY_ID, USER_ID);
        verifyNoInteractions(companyRepository, userRepository);
    }

    @Test
    void rejectsWith403AccessToExistingCompanyIdOfAnotherUser() {
        // Arrange
        when(userCompanyRepository.existsByCompany_IdAndUser_Id(COMPANY_ID, USER_ID)).thenReturn(false);
        when(companyRepository.existsById(COMPANY_ID)).thenReturn(true);

        // Act & Assert
        assertThatThrownBy(() -> service.requireAccess(COMPANY_ID))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void rejectsWith404AccessToMissingCompanyId() {
        // Arrange
        when(userCompanyRepository.existsByCompany_IdAndUser_Id(COMPANY_ID, USER_ID)).thenReturn(false);
        when(companyRepository.existsById(COMPANY_ID)).thenReturn(false);

        // Act & Assert
        assertThatThrownBy(() -> service.requireAccess(COMPANY_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Empresa nao encontrada");
    }

    @Test
    void allowsAccessToCompanyEntityLinkedToCurrentUser() {
        // Arrange
        Company company = new Company();
        company.setId(COMPANY_ID);
        when(userCompanyRepository.existsByCompany_IdAndUser_Id(COMPANY_ID, USER_ID)).thenReturn(true);

        // Act
        service.requireAccess(company);

        // Assert
        verify(userCompanyRepository).existsByCompany_IdAndUser_Id(COMPANY_ID, USER_ID);
        verifyNoInteractions(companyRepository, userRepository);
    }

    @Test
    void rejectsWith403CompanyEntityOfAnotherUser() {
        // Arrange
        Company company = new Company();
        company.setId(COMPANY_ID);
        when(userCompanyRepository.existsByCompany_IdAndUser_Id(COMPANY_ID, USER_ID)).thenReturn(false);

        // Act & Assert
        assertThatThrownBy(() -> service.requireAccess(company))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void rejectsCompanyWithoutIdBeforeCheckingMembership() {
        // Arrange
        Company company = new Company();

        // Act & Assert
        assertThatThrownBy(() -> service.requireAccess(company))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Empresa nao encontrada");
        verifyNoInteractions(companyRepository, userCompanyRepository, userRepository);
    }

    @Test
    void rejectsNullCompanyBeforeCheckingMembership() {
        // Act & Assert
        assertThatThrownBy(() -> service.requireAccess((Company) null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Empresa nao encontrada");
        verifyNoInteractions(companyRepository, userCompanyRepository, userRepository);
    }

    @Test
    void linksNewCompanyToUserAsOwner() {
        // Arrange
        Company company = new Company();
        User user = new User();
        user.setId(USER_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        // Act
        service.linkOwner(company, USER_ID);

        // Assert
        org.mockito.ArgumentCaptor<UserCompany> membershipCaptor = org.mockito.ArgumentCaptor.forClass(UserCompany.class);
        verify(userCompanyRepository).save(membershipCaptor.capture());
        UserCompany membership = membershipCaptor.getValue();
        assertThat(membership.getCompany()).isSameAs(company);
        assertThat(membership.getUser()).isSameAs(user);
        assertThat(membership.getRole()).isEqualTo(UserCompanyRole.OWNER);
        verify(userRepository).findById(USER_ID);
        verifyNoMoreInteractions(userRepository, userCompanyRepository);
        verifyNoInteractions(companyRepository);
    }

    @Test
    void rejectsOwnerLinkWhenUserDoesNotExist() {
        // Arrange
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> service.linkOwner(new Company(), USER_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Usuario nao encontrado");
        verify(userRepository).findById(USER_ID);
        verifyNoMoreInteractions(userRepository);
        verifyNoInteractions(companyRepository, userCompanyRepository);
    }

    private static void authenticateAs(Long userId) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(userId, null, List.of()));
    }
    @Test
    void editorChecksForCompanyObjectAndIdAllowEditorsAndRefuseViewers() {
        Company company = new Company();
        company.setId(COMPANY_ID);
        when(userCompanyRepository.existsByCompany_IdAndUser_Id(COMPANY_ID, USER_ID)).thenReturn(true);
        UserCompany link = new UserCompany();
        link.setRole(UserCompanyRole.MANAGER);
        when(userCompanyRepository.findByCompany_IdAndUser_Id(COMPANY_ID, USER_ID)).thenReturn(Optional.of(link));

        service.requireEditor(company);
        service.requireEditorAccess(COMPANY_ID);

        link.setRole(UserCompanyRole.VIEWER);
        assertThatThrownBy(() -> service.requireEditor(company)).isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("só para consulta");
        assertThatThrownBy(() -> service.requireEditorAccess(COMPANY_ID)).isInstanceOf(ForbiddenException.class);
        assertThat(CompanyAccessService.canEdit(UserCompanyRole.INVESTMENT_MANAGER)).isTrue();
    }

    @Test
    void roleOfACompanyTheUserDoesNotBelongToIsNotFoundOrForbidden() {
        when(userCompanyRepository.findByCompany_IdAndUser_Id(COMPANY_ID, USER_ID)).thenReturn(Optional.empty());
        when(companyRepository.existsById(COMPANY_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.roleIn(COMPANY_ID)).isInstanceOf(ResourceNotFoundException.class);
    }
}
