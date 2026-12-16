package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.QuickEntryDraftDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.Transaction;
import br.edu.uniamerica.parceiro_auto.repository.BankAccountRepository;
import br.edu.uniamerica.parceiro_auto.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

// Monta o rascunho do lancamento de uma linha com as contas e o historico da empresa.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QuickEntryService {

    static final int HISTORY_SIZE = 300;

    private final BankAccountRepository bankAccountRepository;
    private final TransactionRepository transactionRepository;
    private final Clock clock;

    public QuickEntryDraftDTO parse(Company company, String text) {
        var accounts = bankAccountRepository.findByCompany(company).stream()
                .map(a -> new QuickEntry.Account(a.getId(), a.getBankName(), a.isDefaultAccount()))
                .toList();
        return QuickEntry.parse(text, LocalDate.now(clock), accounts, history(company, transactionRepository));
    }

    // Ultimos lancamentos da empresa com categoria ativa, do mais recente para o mais antigo.
    static List<QuickEntry.Past> history(Company company, TransactionRepository repository) {
        return repository.findByCompanyOrderByDateDescIdDesc(company, PageRequest.of(0, HISTORY_SIZE)).stream()
                .filter(t -> t.getTransactionCategory().isActive())
                .map(QuickEntryService::toPast)
                .toList();
    }

    private static QuickEntry.Past toPast(Transaction t) {
        return new QuickEntry.Past(t.getDescription(), t.getType(), t.getTransactionCategory().getId(),
                t.getTransactionCategory().getName(), t.getBankAccount().getId(), t.getMethod());
    }
}
