package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.AccountForecastDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.DailyBalanceDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.FreeBalanceDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.SpendAnswerDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.SpendRequestDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxDueDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;
import br.edu.uniamerica.parceiro_auto.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// Junta a previsao de todas as contas com o cofrinho do imposto e responde o "posso gastar?".
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FreeBalanceService {

    public static final int HORIZON_DAYS = 90;

    private final CashForecastService forecastService;
    private final TaxSettingService taxSettingService;
    private final TransactionRepository transactionRepository;
    private final Clock clock;

    private record Snapshot(BigDecimal bank, List<TaxDueDTO> dues, boolean configured, List<DailyBalanceDTO> free) {}

    public FreeBalanceDTO summary(Company company) {
        Snapshot snapshot = snapshot(company);
        LocalDate today = LocalDate.now(clock);
        BigDecimal reserved = TaxReserve.reservedOn(snapshot.dues(), today);
        DailyBalanceDTO lowest = snapshot.free().stream()
                .min(Comparator.comparing(DailyBalanceDTO::balance)).orElse(null);
        return new FreeBalanceDTO(snapshot.bank(), reserved, snapshot.bank().subtract(reserved),
                snapshot.configured(), snapshot.dues(),
                lowest == null ? null : lowest.balance(), lowest == null ? null : lowest.date());
    }

    public SpendAnswerDTO simulate(Company company, SpendRequestDTO dto) {
        LocalDate today = LocalDate.now(clock);
        if (dto.date().isBefore(today) || dto.date().isAfter(today.plusDays(HORIZON_DAYS))) {
            throw new IllegalArgumentException("A data do gasto deve ficar entre hoje e os proximos 90 dias");
        }
        Snapshot snapshot = snapshot(company);
        if (snapshot.free().isEmpty()) {
            throw new IllegalArgumentException("Cadastre uma conta bancaria para simular um gasto");
        }
        return FreeBalance.check(snapshot.free(), dto.date(), dto.value());
    }

    private Snapshot snapshot(Company company) {
        LocalDate today = LocalDate.now(clock);
        LocalDate horizon = today.plusDays(HORIZON_DAYS);
        List<AccountForecastDTO> accounts = forecastService.forecast(company, HORIZON_DAYS);

        BigDecimal bank = accounts.stream().map(AccountForecastDTO::currentBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<DailyBalanceDTO> total = FreeBalance.total(accounts.stream().map(AccountForecastDTO::days).toList());

        var setting = taxSettingService.settingOf(company);
        List<TaxDueDTO> dues = setting
                .map(s -> TaxReserve.dues(s, revenue(company, accounts, today, horizon), today, horizon))
                .orElse(List.of());
        return new Snapshot(bank, dues, setting.isPresent(), FreeBalance.curve(total, dues));
    }

    // Entradas ja lancadas desde o mes anterior e as previstas pelas recorrencias.
    private List<TaxReserve.Entry> revenue(Company company, List<AccountForecastDTO> accounts,
                                           LocalDate today, LocalDate horizon) {
        List<TaxReserve.Entry> entries = new ArrayList<>();
        LocalDate since = YearMonth.from(today).minusMonths(1).atDay(1);
        transactionRepository.findByCompanyAndDateBetween(company, since, horizon).stream()
                .filter(t -> t.getType() == TransactionType.ENTRADA)
                .forEach(t -> entries.add(new TaxReserve.Entry(t.getDate(), t.getValue())));
        accounts.stream().flatMap(a -> a.movements().stream())
                .filter(m -> m.type() == TransactionType.ENTRADA)
                .forEach(m -> entries.add(new TaxReserve.Entry(m.date(), m.value())));
        return entries;
    }
}
