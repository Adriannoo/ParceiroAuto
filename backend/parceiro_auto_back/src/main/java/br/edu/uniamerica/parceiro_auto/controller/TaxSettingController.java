package br.edu.uniamerica.parceiro_auto.controller;

import br.edu.uniamerica.parceiro_auto.controller.dto.ApiResponse;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxSettingDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxSettingRequestDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import br.edu.uniamerica.parceiro_auto.service.TaxSettingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@Tag(name = "Cofrinho do imposto")
@RestController
@RequestMapping("api/tax-settings")
@RequiredArgsConstructor
public class TaxSettingController {

    private final TaxSettingService service;
    private final CompanyAccessService companyAccessService;

    // GET: como a empresa paga o DAS (ou a sugestao, se ainda nao informou).
    @GetMapping("/company/{companyId}")
    @Operation(summary = "Ver como a empresa paga o DAS")
    public ResponseEntity<ApiResponse<TaxSettingDTO>> get(@PathVariable Long companyId) {
        Company company = companyAccessService.requireCompany(companyId);
        return ResponseEntity.ok(new ApiResponse<>("Configuracao do DAS encontrada!", service.get(company)));
    }

    // PUT: valor fixo (MEI) ou aliquota (Simples) e o dia de vencimento.
    @PutMapping("/company/{companyId}")
    @Operation(summary = "Informar como a empresa paga o DAS")
    public ResponseEntity<ApiResponse<TaxSettingDTO>> save(
            @PathVariable Long companyId,
            @Valid @RequestBody TaxSettingRequestDTO dto
    ) {
        Company company = companyAccessService.requireCompany(companyId);
        return ResponseEntity.ok(new ApiResponse<>("Configuracao do DAS salva!", service.save(company, dto)));
    }

    // POST: marca o DAS do mes como pago (ex.: competence=2026-11).
    @PostMapping("/company/{companyId}/paid")
    @Operation(summary = "Marcar o DAS de um mes como pago")
    public ResponseEntity<ApiResponse<TaxSettingDTO>> markPaid(
            @PathVariable Long companyId,
            @RequestParam YearMonth competence
    ) {
        Company company = companyAccessService.requireCompany(companyId);
        return ResponseEntity.ok(new ApiResponse<>("DAS marcado como pago!", service.markPaid(company, competence)));
    }
}
