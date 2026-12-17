package br.edu.uniamerica.parceiro_auto.entity;

import jakarta.persistence.Column;
import br.edu.uniamerica.parceiro_auto.entity.enums.CodePurpose;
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

import java.time.Instant;

// Codigo de 6 digitos pendente (confirmar e-mail, senha nova, entrar, trocar e-mail ou recuperacao).
// Um por pessoa por vez. So o hash fica no banco.
@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = {"user", "codeHash"})
@EqualsAndHashCode(of = "id")
@Entity
@Table(name = "email_verification")
public class EmailVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fk_id_user", nullable = false, unique = true)
    private User user;

    @Column(name = "code_hash", nullable = false, length = 255)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Column(nullable = false)
    private int attempts;

    // Quando o cadastro pendente comecou (o reenvio nao muda).
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    // Janela de 1 hora do teto de envios e quantos codigos sairam nela.
    @Column(name = "window_started_at", nullable = false)
    private Instant windowStartedAt;

    @Column(nullable = false)
    private int sends;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CodePurpose purpose = CodePurpose.CONFIRM_EMAIL;

    // Endereco novo: troca de e-mail e recuperacao pelo dono da empresa.
    @Column(name = "target_email", length = 50)
    private String targetEmail;
}
