package br.edu.uniamerica.parceiro_auto.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.util.ArrayList;
import java.util.List;

// Tipo de negocio (comercio, restaurante, artesanato...) escolhido no cadastro da empresa.
// Define as categorias de lancamento que a empresa ganha ao nascer.
@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = "categories")
@EqualsAndHashCode(of = "id")
@Entity
@Table(name = "business_type")
public class BusinessType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(nullable = false, length = 160)
    private String description;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean active = true;

    @OneToMany(mappedBy = "businessType", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    @OrderBy("position")
    private List<BusinessTypeCategory> categories = new ArrayList<>();
}
