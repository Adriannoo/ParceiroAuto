package br.edu.uniamerica.parceiro_auto.controller;

import br.edu.uniamerica.parceiro_auto.controller.dto.ApiResponse;
import br.edu.uniamerica.parceiro_auto.controller.dto.businesstype.BusinessTypeResponseDTO;
import br.edu.uniamerica.parceiro_auto.service.BusinessTypeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Tipos de negocio")
@RestController
@RequestMapping("api/business-types")
@RequiredArgsConstructor
public class BusinessTypeController {

    private final BusinessTypeService businessTypeService;

    // GET localhost:8080/api/business-types
    @GetMapping
    @Operation(summary = "Listar tipos de negócio e as categorias que cada um cria")
    public ResponseEntity<ApiResponse<List<BusinessTypeResponseDTO>>> list() {
        List<BusinessTypeResponseDTO> types = businessTypeService.listActive().stream()
                .map(BusinessTypeResponseDTO::from)
                .toList();
        return ResponseEntity.ok(new ApiResponse<>("Tipos de negocio listados", types));
    }
}
