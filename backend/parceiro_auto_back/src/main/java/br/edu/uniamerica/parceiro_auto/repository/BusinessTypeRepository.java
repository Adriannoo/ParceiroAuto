package br.edu.uniamerica.parceiro_auto.repository;

import br.edu.uniamerica.parceiro_auto.entity.BusinessType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BusinessTypeRepository extends JpaRepository<BusinessType, Long> {

    @EntityGraph(attributePaths = "categories")
    List<BusinessType> findByActiveTrueOrderByPosition();

    @EntityGraph(attributePaths = "categories")
    Optional<BusinessType> findByCodeAndActiveTrue(String code);
}
