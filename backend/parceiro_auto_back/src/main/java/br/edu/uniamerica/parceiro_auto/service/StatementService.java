package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.StatementItemDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.StatementResultDTO;
import br.edu.uniamerica.parceiro_auto.entity.BankAccount;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

// Le o extrato colado e mostra o que ja esta lancado e o que falta. Nada e salvo aqui:
// o dono lanca as linhas novas pela rota normal de movimentacoes.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StatementService {

    private final AccountLookup accountLookup;
    private final TransactionRepository transactionRepository;

    public StatementResultDTO match(Company company, Long accountId, String text) {
        BankAccount account = accountLookup.require(company, accountId);
        List<Statement.Line> lines = Statement.parse(text);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException(
                    "Nenhuma linha reconhecida. Use um arquivo OFX ou linhas 'data;descricao;valor'");
        }
        LocalDate first = lines.stream().map(Statement.Line::date).min(Comparator.naturalOrder()).orElseThrow()
                .minusDays(Statement.DAY_TOLERANCE);
        LocalDate last = lines.stream().map(Statement.Line::date).max(Comparator.naturalOrder()).orElseThrow()
                .plusDays(Statement.DAY_TOLERANCE);
        var existing = transactionRepository.findByBankAccountOrderByDateDescIdDesc(account).stream()
                .filter(t -> !t.getDate().isBefore(first) && !t.getDate().isAfter(last))
                .map(t -> new Statement.Existing(t.getId(), t.getDate(), t.getType(), t.getValue()))
                .toList();

        List<StatementItemDTO> items = Statement.match(lines, existing,
                QuickEntryService.history(company, transactionRepository));
        int found = (int) items.stream().filter(i -> i.status() == StatementItemDTO.Status.ENCONTRADO).count();
        return new StatementResultDTO(account.getId(), items.size(), found, items);
    }
}
