package br.edu.uniamerica.parceiro_auto.repository;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.CompanyInvite;
import org.springframework.data.jpa.repository.EntityGraph;
import br.edu.uniamerica.parceiro_auto.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CompanyInviteRepository extends JpaRepository<CompanyInvite, Long> {

    @EntityGraph(attributePaths = {"company", "invitedBy"})
    List<CompanyInvite> findByEmailOrderByCreatedAt(String email);

    List<CompanyInvite> findByCompanyOrderByCreatedAt(Company company);

    Optional<CompanyInvite> findByIdAndEmail(Long id, String email);

    Optional<CompanyInvite> findByIdAndCompany(Long id, Company company);

    boolean existsByCompanyAndEmail(Company company, String email);

    long countByCompany(Company company);

    void deleteByCompany(Company company);

    // Conta excluida: os convites que ela mandou continuam valendo, sem o nome de quem convidou.
    @Modifying
    @Query("update CompanyInvite i set i.invitedBy = null where i.invitedBy = :user")
    void clearInviter(User user);
}
