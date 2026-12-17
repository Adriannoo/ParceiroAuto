package br.edu.uniamerica.parceiro_auto.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import br.edu.uniamerica.parceiro_auto.entity.User;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

  User findByLogin(String normalizedLogin);

  // Conferida a cada requisicao pelo filtro do JWT: so a versao, sem carregar a conta inteira.
  @Query("select u.sessionVersion from User u where u.id = :id")
  Optional<Integer> findSessionVersionById(Long id);
}
