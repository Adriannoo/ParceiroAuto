package br.edu.uniamerica.parceiro_auto.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import br.edu.uniamerica.parceiro_auto.entity.User;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

  User findByLogin(String normalizedLogin);

  // Conferida a cada requisicao pelo filtro do JWT: so a versao, sem carregar a conta inteira.
  @Query("select u.sessionVersion from User u where u.id = :id")
  Optional<Integer> findSessionVersionById(Long id);

  // Trava a linha da pessoa ate o fim da transacao: pedidos de codigo simultaneos passam um de cada vez.
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select u from User u where u.id = :id")
  Optional<User> lockById(Long id);
}
