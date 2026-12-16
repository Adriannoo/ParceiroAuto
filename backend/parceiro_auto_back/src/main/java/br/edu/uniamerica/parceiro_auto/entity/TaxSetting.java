package br.edu.uniamerica.parceiro_auto.entity;

import br.edu.uniamerica.parceiro_auto.entity.enums.TaxMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.LocalDate;

// Como a empresa paga o DAS. Uma linha por empresa.
@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = "company")
@EqualsAndHashCode(of = "id")
@Entity
@Table(name = "tax_setting")
public class TaxSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fk_id_company", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Company company;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TaxMode mode;

    // FIXO: valor em reais. PERCENTUAL: aliquota (6.00 = 6%).
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "due_day", nullable = false)
    private int dueDay;

    // Primeiro dia do ultimo mes de competencia ja pago.
    @Column(name = "paid_through")
    private LocalDate paidThrough;
}
