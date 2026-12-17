package br.edu.uniamerica.parceiro_auto.entity;

import br.edu.uniamerica.parceiro_auto.entity.enums.UserCompanyRole;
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

import java.time.Instant;

// Convite para participar de uma empresa. Fica pendente ate a pessoa com esse e-mail aceitar ou recusar.
@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = {"company", "invitedBy"})
@EqualsAndHashCode(of = "id")
@Entity
@Table(name = "company_invite", uniqueConstraints = @UniqueConstraint(columnNames = {"fk_id_company", "email"}))
public class CompanyInvite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_company", nullable = false)
    private Company company;

    @Column(nullable = false, length = 50)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserCompanyRole role;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_invited_by")
    private User invitedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
