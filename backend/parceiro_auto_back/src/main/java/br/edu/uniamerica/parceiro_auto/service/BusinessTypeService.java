package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.BusinessType;
import br.edu.uniamerica.parceiro_auto.repository.BusinessTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

// Tipos de negocio oferecidos no cadastro da empresa e a escolha de um deles.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BusinessTypeService {

    static final String DEFAULT_CODE = "GERAL";

    private final BusinessTypeRepository repository;

    public List<BusinessType> listActive() {
        return repository.findByActiveTrueOrderByPosition();
    }

    /**
     * Sem escolha, a empresa fica com o tipo "Geral" (se existir no banco).
     * Um codigo que nao existe e recusado, para nao criar a empresa com categorias erradas.
     */
    public BusinessType resolve(String code) {
        if (code == null || code.isBlank()) {
            return repository.findByCodeAndActiveTrue(DEFAULT_CODE).orElse(null);
        }
        return repository.findByCodeAndActiveTrue(code.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new IllegalArgumentException("Tipo de negócio inválido."));
    }
}
