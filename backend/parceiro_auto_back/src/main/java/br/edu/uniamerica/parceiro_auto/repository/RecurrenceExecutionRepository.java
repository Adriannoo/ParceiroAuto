package br.edu.uniamerica.parceiro_auto.repository;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.RecurrenceExecution;
import br.edu.uniamerica.parceiro_auto.entity.RecurrenceRule;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface RecurrenceExecutionRepository extends JpaRepository<RecurrenceExecution, Long> {

    boolean existsByRecurrenceRuleAndOccurrenceDate(RecurrenceRule rule, LocalDate occurrenceDate);

    // Lancamentos gerados automaticamente para a empresa, mais recentes primeiro.
    @Query("""
            select e from RecurrenceExecution e
            join fetch e.generatedTransaction t
            where t.company = :company and e.occurrenceDate >= :since
            order by e.occurrenceDate desc, e.id desc
            """)
    List<RecurrenceExecution> findGeneratedByCompanySince(
            @Param("company") Company company, @Param("since") LocalDate since, Pageable pageable);
}
