package br.edu.uniamerica.parceiro_auto.controller;

import br.edu.uniamerica.parceiro_auto.controller.dto.ApiResponse;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.ReconcileRequestDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.ReconcileResultDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.StatementRequestDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.StatementResultDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import br.edu.uniamerica.parceiro_auto.service.ReconciliationService;
import br.edu.uniamerica.parceiro_auto.service.StatementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Conferencia de uma conta com o banco. As duas rotas so leem: nada e lancado ou alterado.
@Tag(name = "Conferencia de conta")
@RestController
@RequestMapping("api/account-check/company/{companyId}/accounts/{accountId}")
@RequiredArgsConstructor
public class AccountCheckController {

    private final ReconciliationService reconciliationService;
    private final StatementService statementService;
    private final CompanyAccessService companyAccessService;

    // POST: o dono informa o saldo real e recebe a diferenca e as pistas.
    @PostMapping("/reconcile")
    @Operation(summary = "Comparar o saldo real com o do sistema")
    public ResponseEntity<ApiResponse<ReconcileResultDTO>> reconcile(
            @PathVariable Long companyId,
            @PathVariable Long accountId,
            @Valid @RequestBody ReconcileRequestDTO dto
    ) {
        Company company = companyAccessService.requireCompany(companyId);
        return ResponseEntity.ok(new ApiResponse<>("Conferencia calculada!",
                reconciliationService.reconcile(company, accountId, dto.realBalance())));
    }

    // POST: o dono cola o extrato (OFX ou texto) e ve o que ja esta lancado e o que falta.
    @PostMapping("/statement")
    @Operation(summary = "Casar um extrato com os lancamentos da conta")
    public ResponseEntity<ApiResponse<StatementResultDTO>> statement(
            @PathVariable Long companyId,
            @PathVariable Long accountId,
            @Valid @RequestBody StatementRequestDTO dto
    ) {
        Company company = companyAccessService.requireCompany(companyId);
        return ResponseEntity.ok(new ApiResponse<>("Extrato conferido!",
                statementService.match(company, accountId, dto.text())));
    }
}
