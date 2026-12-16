package br.edu.uniamerica.parceiro_auto.controller;

import br.edu.uniamerica.parceiro_auto.controller.dto.ApiResponse;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.QuickEntryDraftDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.QuickEntryRequestDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import br.edu.uniamerica.parceiro_auto.service.QuickEntryService;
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

@Tag(name = "Lancamento de uma linha")
@RestController
@RequestMapping("api/quick-entry")
@RequiredArgsConstructor
public class QuickEntryController {

    private final QuickEntryService service;
    private final CompanyAccessService companyAccessService;

    // POST: transforma "gasolina 120 ontem itau" em um rascunho de movimentacao (nada e salvo).
    @PostMapping("/company/{companyId}/parse")
    @Operation(summary = "Montar um lancamento a partir de uma frase")
    public ResponseEntity<ApiResponse<QuickEntryDraftDTO>> parse(
            @PathVariable Long companyId,
            @Valid @RequestBody QuickEntryRequestDTO dto
    ) {
        Company company = companyAccessService.requireCompany(companyId);
        return ResponseEntity.ok(new ApiResponse<>("Rascunho montado!", service.parse(company, dto.text())));
    }
}
