package br.edu.uniamerica.parceiro_auto.repository;

import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.TaxSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TaxSettingRepository extends JpaRepository<TaxSetting, Long> {

    Optional<TaxSetting> findByCompany(Company company);
}
