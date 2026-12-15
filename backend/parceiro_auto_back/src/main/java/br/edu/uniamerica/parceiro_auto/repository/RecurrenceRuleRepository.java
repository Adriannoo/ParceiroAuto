package br.edu.uniamerica.parceiro_auto.repository;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.RecurrenceRule;
import br.edu.uniamerica.parceiro_auto.entity.Transaction;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RecurrenceRuleRepository extends JpaRepository<RecurrenceRule, Long> {
    Optional<RecurrenceRule> findByTransaction(Transaction transaction);

    // Uma consulta atende todas as movimentacoes da pagina/lista.
    List<RecurrenceRule> findByTransactionIn(List<Transaction> transactions);

    List<RecurrenceRule> findByTransactionCompany(Company company);

    // Regras com ocorrencias possivelmente pendentes: o cursor ainda nao chegou em hoje
    // e a regra nao terminou antes do cursor.
    @Query("""
            select r.id from RecurrenceRule r
            where r.lastExecution < :today
              and (r.endDate is null or r.lastExecution < r.endDate)
            order by r.id
            """)
    List<Long> findDueIds(@Param("today") LocalDate today);

    // Trava a linha da regra ate o fim da transacao: duas execucoes do job
    // processam a mesma regra uma depois da outra, nunca juntas.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RecurrenceRule r where r.id = :id")
    Optional<RecurrenceRule> findLockedById(@Param("id") Long id);
}
