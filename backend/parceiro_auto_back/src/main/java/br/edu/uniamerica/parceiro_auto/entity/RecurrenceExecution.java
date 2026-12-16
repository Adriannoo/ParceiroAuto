package br.edu.uniamerica.parceiro_auto.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDate;
import java.time.LocalDateTime;

// Uma ocorrencia ja processada de uma regra. A chave unica (regra, data) e a
// garantia final contra lancamento duplicado.
@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = {"recurrenceRule", "generatedTransaction"})
@EqualsAndHashCode(of = "id")
@Entity
@Table(name = "recurrence_execution", uniqueConstraints = @UniqueConstraint(
        name = "uk_recurrence_execution_rule_date",
        columnNames = {"fk_id_recurrence_rule", "occurrence_date"}))
public class RecurrenceExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fk_id_recurrence_rule", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private RecurrenceRule recurrenceRule;

    @Column(name = "occurrence_date", nullable = false)
    private LocalDate occurrenceDate;

    // Nulo quando o dono apagou o lancamento gerado.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_transaction")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Transaction generatedTransaction;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
