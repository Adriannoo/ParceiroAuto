package br.edu.uniamerica.parceiro_auto.repository;

import br.edu.uniamerica.parceiro_auto.entity.enums.CodePurpose;

import br.edu.uniamerica.parceiro_auto.entity.EmailVerification;
import br.edu.uniamerica.parceiro_auto.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {

    Optional<EmailVerification> findByUser(User user);

    // Trava a linha ao conferir o codigo: tentativas simultaneas nao passam do limite.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from EmailVerification v where v.user = :user")
    Optional<EmailVerification> findForCheck(User user);

    // Recuperacao pelo dono: o codigo foi para o endereco novo, que ainda nao e o login de ninguem.
    @Query("select v from EmailVerification v join fetch v.user where v.purpose = :purpose and lower(v.targetEmail) = :email")
    List<EmailVerification> findByPurposeAndTarget(CodePurpose purpose, String email);

    void deleteByUser(User user);
}
