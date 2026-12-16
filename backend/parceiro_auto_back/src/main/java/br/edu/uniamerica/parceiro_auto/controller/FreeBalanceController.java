package br.edu.uniamerica.parceiro_auto.controller;

import br.edu.uniamerica.parceiro_auto.controller.dto.ApiResponse;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.FreeBalanceDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.SpendAnswerDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.SpendRequestDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import br.edu.uniamerica.parceiro_auto.service.FreeBalanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Saldo livre")
@RestController
@RequestMapping("api/free-balance")
@RequiredArgsConstructor
public class FreeBalanceController {

    private final FreeBalanceService service;
    private final CompanyAccessService companyAccessService;

    // GET: saldo das contas, quanto ja e do imposto e o que sobra.
    @GetMapping("/company/{companyId}")
    @Operation(summary = "Ver o saldo livre da empresa")
    public ResponseEntity<ApiResponse<FreeBalanceDTO>> summary(@PathVariable Long companyId) {
        Company company = companyAccessService.requireCompany(companyId);
        return ResponseEntity.ok(new ApiResponse<>("Saldo livre calculado!", service.summary(company)));
    }

    // POST: "posso gastar R$ X no dia Y?" (simulacao, nada e lancado).
    @PostMapping("/company/{companyId}/simulate")
    @Operation(summary = "Simular um gasto contra a previsao")
    public ResponseEntity<ApiResponse<SpendAnswerDTO>> simulate(
            @PathVariable Long companyId,
            @Valid @RequestBody SpendRequestDTO dto
    ) {
        Company company = companyAccessService.requireCompany(companyId);
        return ResponseEntity.ok(new ApiResponse<>("Simulacao calculada!", service.simulate(company, dto)));
    }
}
