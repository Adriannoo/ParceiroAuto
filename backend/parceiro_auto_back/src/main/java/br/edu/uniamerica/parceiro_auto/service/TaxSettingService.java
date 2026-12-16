package br.edu.uniamerica.parceiro_auto.service;

import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxSettingDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxSettingRequestDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.TaxSetting;
import br.edu.uniamerica.parceiro_auto.entity.enums.TaxMode;
import br.edu.uniamerica.parceiro_auto.entity.enums.TaxRegime;
import br.edu.uniamerica.parceiro_auto.repository.TaxSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Optional;

// Guarda como a empresa paga o DAS e qual foi o ultimo mes pago.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TaxSettingService {

    // O DAS do MEI e do Simples vence no dia 20 do mes seguinte.
    static final int DEFAULT_DUE_DAY = 20;
    private static final BigDecimal MAX_RATE = BigDecimal.valueOf(100);

    private final TaxSettingRepository repository;

    public TaxSettingDTO get(Company company) {
        return repository.findByCompany(company)
                .map(TaxSettingService::toDTO)
                .orElseGet(() -> new TaxSettingDTO(false, suggestedMode(company), null, DEFAULT_DUE_DAY, null));
    }

    // Configuracao usada nos calculos; vazio se a empresa ainda nao informou.
    public Optional<TaxReserve.Setting> settingOf(Company company) {
        return repository.findByCompany(company).map(setting -> new TaxReserve.Setting(setting.getMode(),
                setting.getAmount(), setting.getDueDay(), paidThrough(setting)));
    }

    @Transactional
    public TaxSettingDTO save(Company company, TaxSettingRequestDTO dto) {
        if (dto.mode() == TaxMode.PERCENTUAL && dto.amount().compareTo(MAX_RATE) > 0) {
            throw new IllegalArgumentException("A aliquota do DAS deve ficar entre 0 e 100%");
        }
        TaxSetting setting = repository.findByCompany(company).orElseGet(() -> {
            TaxSetting created = new TaxSetting();
            created.setCompany(company);
            return created;
        });
        setting.setMode(dto.mode());
        setting.setAmount(dto.amount());
        setting.setDueDay(dto.dueDay());
        return toDTO(repository.save(setting));
    }

    // Marca o DAS do mes como pago: ele e os anteriores saem do cofrinho.
    @Transactional
    public TaxSettingDTO markPaid(Company company, YearMonth competence) {
        TaxSetting setting = repository.findByCompany(company)
                .orElseThrow(() -> new IllegalArgumentException("Informe antes como a empresa paga o DAS"));
        YearMonth current = paidThrough(setting);
        if (current == null || competence.isAfter(current)) {
            setting.setPaidThrough(competence.atDay(1));
        }
        return toDTO(repository.save(setting));
    }

    private static TaxMode suggestedMode(Company company) {
        return company.getTaxRegime() == TaxRegime.MEI ? TaxMode.FIXO : TaxMode.PERCENTUAL;
    }

    private static YearMonth paidThrough(TaxSetting setting) {
        return setting.getPaidThrough() == null ? null : YearMonth.from(setting.getPaidThrough());
    }

    private static TaxSettingDTO toDTO(TaxSetting setting) {
        return new TaxSettingDTO(true, setting.getMode(), setting.getAmount(), setting.getDueDay(),
                paidThrough(setting));
    }
}
