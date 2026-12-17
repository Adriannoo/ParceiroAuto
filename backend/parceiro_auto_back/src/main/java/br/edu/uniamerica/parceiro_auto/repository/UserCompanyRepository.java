package br.edu.uniamerica.parceiro_auto.repository;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.UserCompany;
import br.edu.uniamerica.parceiro_auto.entity.enums.UserCompanyRole;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserCompanyRepository extends JpaRepository<UserCompany, Long> {
    boolean existsByCompany_IdAndUser_Id(Long companyId, Long userId);

    Optional<UserCompany> findByCompany_IdAndUser_Id(Long companyId, Long userId);

    @EntityGraph(attributePaths = "user")
    List<UserCompany> findByCompanyOrderById(Company company);

    @EntityGraph(attributePaths = "company")
    List<UserCompany> findByUser(User user);

    long countByCompanyAndRole(Company company, UserCompanyRole role);

    void deleteByCompany(Company company);
}
