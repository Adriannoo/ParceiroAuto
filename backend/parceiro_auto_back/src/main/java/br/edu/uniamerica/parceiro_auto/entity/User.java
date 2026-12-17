package br.edu.uniamerica.parceiro_auto.entity;

import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = {"userCompanies", "password"})
@EqualsAndHashCode(of = "id")
@Entity
@Table(name = "app_user")
public class User {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true, length = 50)
  private String login;

  @Column(length = 100)
  private String name;

  @Column(nullable = false, length = 255)
  private String password;

  // Conta nova so entra depois de confirmar o codigo enviado por e-mail.
  @Column(name = "email_verified", nullable = false)
  private boolean emailVerified;

  @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
  private List<UserCompany> userCompanies;
}
