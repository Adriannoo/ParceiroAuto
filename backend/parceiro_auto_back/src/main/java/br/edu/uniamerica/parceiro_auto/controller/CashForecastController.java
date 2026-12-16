package br.edu.uniamerica.parceiro_auto.controller;

import br.edu.uniamerica.parceiro_auto.controller.dto.ApiResponse;
import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.AccountForecastDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.GeneratedTransactionDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.service.CashForecastService;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Previsao de caixa")
@RestController
@RequestMapping("api/cash-forecast")
@RequiredArgsConstructor
public class CashForecastController {

    private static final int GENERATED_LIMIT = 5;

    private final CashForecastService forecastService;
    private final CompanyAccessService companyAccessService;

    // GET: saldo previsto por conta, dia a dia, com o primeiro dia negativo.
    @GetMapping("/company/{companyId}")
    @Operation(summary = "Prever o saldo das contas da empresa")
    public ResponseEntity<ApiResponse<List<AccountForecastDTO>>> forecast(
            @PathVariable Long companyId,
            @RequestParam(defaultValue = "90") int days
    ) {
        Company company = companyAccessService.requireCompany(companyId);
        return ResponseEntity.ok(new ApiResponse<>(
                "Previsao de saldo calculada com sucesso!",
                forecastService.forecast(company, days)
        ));
    }

    // GET: lancamentos criados automaticamente pelas recorrencias nos ultimos dias.
    @GetMapping("/company/{companyId}/generated")
    @Operation(summary = "Listar lancamentos gerados pelas recorrencias")
    public ResponseEntity<ApiResponse<List<GeneratedTransactionDTO>>> generated(
            @PathVariable Long companyId,
            @RequestParam(defaultValue = "7") int days
    ) {
        Company company = companyAccessService.requireCompany(companyId);
        return ResponseEntity.ok(new ApiResponse<>(
                "Lancamentos automaticos listados com sucesso!",
                forecastService.recentGenerated(company, Math.clamp(days, 1, 90), GENERATED_LIMIT)
        ));
    }
}
