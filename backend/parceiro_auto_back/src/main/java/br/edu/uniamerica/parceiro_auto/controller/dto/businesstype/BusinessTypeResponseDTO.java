package br.edu.uniamerica.parceiro_auto.controller.dto.businesstype;

import br.edu.uniamerica.parceiro_auto.entity.BusinessType;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;

import java.util.List;

public record BusinessTypeResponseDTO(String code, String name, String description, List<Category> categories) {

    public record Category(String name, TransactionType type) {
    }

    public static BusinessTypeResponseDTO from(BusinessType type) {
        return new BusinessTypeResponseDTO(type.getCode(), type.getName(), type.getDescription(),
                type.getCategories().stream().map(c -> new Category(c.getName(), c.getType())).toList());
    }
}
