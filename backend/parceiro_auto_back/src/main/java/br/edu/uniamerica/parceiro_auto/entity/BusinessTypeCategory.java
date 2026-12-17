package br.edu.uniamerica.parceiro_auto.entity;

import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

// Categoria-modelo de um tipo de negocio: vira uma categoria de verdade quando a empresa e criada.
@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = "businessType")
@EqualsAndHashCode(of = "id")
@Entity
@Table(
        name = "business_type_category",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_business_type_category_name",
                columnNames = {"fk_id_business_type", "name"}
        )
)
public class BusinessTypeCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_business_type", nullable = false)
    private BusinessType businessType;

    @Column(nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private TransactionType type;

    @Column(nullable = false)
    private int position;
}
