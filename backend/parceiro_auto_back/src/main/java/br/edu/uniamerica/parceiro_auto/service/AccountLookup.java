package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.entity.BankAccount;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.exception.ResourceNotFoundException;
import br.edu.uniamerica.parceiro_auto.repository.BankAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// Busca a conta dentro da empresa. Conta de outra empresa responde como inexistente,
// para nao revelar que o ID existe.
@Component
@RequiredArgsConstructor
public class AccountLookup {

    static final String NOT_FOUND = "Conta bancaria nao encontrada!";

    private final BankAccountRepository repository;

    public BankAccount require(Company company, Long accountId) {
        return repository.findById(accountId)
                .filter(account -> account.getCompany().getId().equals(company.getId()))
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND));
    }
}
