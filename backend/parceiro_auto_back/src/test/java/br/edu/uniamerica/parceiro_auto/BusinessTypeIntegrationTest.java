package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.dto.company.CompanyRequestDTO;
import br.edu.uniamerica.parceiro_auto.entity.BusinessType;
import br.edu.uniamerica.parceiro_auto.entity.BusinessTypeCategory;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.TransactionCategory;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.entity.enums.CompanySize;
import br.edu.uniamerica.parceiro_auto.entity.enums.LegalNature;
import br.edu.uniamerica.parceiro_auto.entity.enums.TaxRegime;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;
import br.edu.uniamerica.parceiro_auto.repository.BusinessTypeRepository;
import br.edu.uniamerica.parceiro_auto.repository.CompanyRepository;
import br.edu.uniamerica.parceiro_auto.repository.TransactionCategoryRepository;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
import br.edu.uniamerica.parceiro_auto.service.CompanyService;
import br.edu.uniamerica.parceiro_auto.service.BusinessTypeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

// A empresa nasce com as categorias do tipo de negocio escolhido, lidas do banco.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:businesstypes;NON_KEYWORDS=TRANSACTION,VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "spring.jpa.open-in-view=false", "integrations.brasil-api.url=http://127.0.0.1:1"
})
class BusinessTypeIntegrationTest {

    @Autowired CompanyService companyService;
    @Autowired BusinessTypeService businessTypeService;
    @Autowired BusinessTypeRepository businessTypes;
    @Autowired CompanyRepository companies;
    @Autowired TransactionCategoryRepository categories;
    @Autowired UserRepository users;

    @BeforeEach
    void seed() {
        if (!businessTypes.findAll().isEmpty()) {
            return;
        }
        businessTypes.saveAndFlush(type("GERAL", "Geral", 1, "Vendas"));
        businessTypes.saveAndFlush(type("ALIMENTACAO", "Restaurante e alimentação", 2, "Delivery", "Insumos e alimentos", "Gás"));
    }

    @Test
    void companyGetsTheCategoriesOfTheChosenTypeWithAccents() {
        Company company = companyService.createCompany(request("11222333000181", "alimentacao"), owner());

        assertThat(companies.findById(company.getId()).orElseThrow().getBusinessType().getId())
                .isEqualTo(businessTypes.findByCodeAndActiveTrue("ALIMENTACAO").orElseThrow().getId());
        assertThat(categories.findByCompanyOrderByName(company))
                .extracting(TransactionCategory::getName, TransactionCategory::getType)
                .containsExactlyInAnyOrder(
                        tuple("Delivery", TransactionType.ENTRADA),
                        tuple("Insumos e alimentos", TransactionType.SAIDA),
                        tuple("Gás", TransactionType.SAIDA));
    }

    @Test
    void withoutChoiceTheCompanyIsGeneralAndUnknownTypeIsRefused() {
        Company general = companyService.createCompany(request("04252011000110", null), owner());
        assertThat(categories.findByCompanyOrderByName(general)).extracting(TransactionCategory::getName)
                .containsExactly("Vendas");

        assertThatThrownBy(() -> companyService.createCompany(request("33014556000196", "PADARIA_ESPACIAL"), owner()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Tipo de negócio inválido.");
        assertThat(companies.findByCnpj("33014556000196")).isNull();
    }

    @Test
    void listsActiveTypesInOrderWithTheirCategories() {
        assertThat(businessTypeService.listActive()).extracting(BusinessType::getCode)
                .containsExactly("GERAL", "ALIMENTACAO");
        assertThat(businessTypeService.listActive().get(1).getCategories())
                .extracting(BusinessTypeCategory::getName)
                .containsExactly("Delivery", "Insumos e alimentos", "Gás");
    }

    private static BusinessType type(String code, String name, int position, String... names) {
        BusinessType type = new BusinessType();
        type.setCode(code);
        type.setName(name);
        type.setDescription(name);
        type.setPosition(position);
        for (int i = 0; i < names.length; i++) {
            BusinessTypeCategory category = new BusinessTypeCategory();
            category.setBusinessType(type);
            category.setName(names[i]);
            category.setType(i == 0 ? TransactionType.ENTRADA : TransactionType.SAIDA);
            category.setPosition(i + 1);
            type.getCategories().add(category);
        }
        return type;
    }

    private Long owner() {
        User user = new User();
        user.setLogin("dono-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com");
        user.setName("Dono");
        user.setPassword("{noop}x");
        return users.saveAndFlush(user).getId();
    }

    private static CompanyRequestDTO request(String cnpj, String businessType) {
        return new CompanyRequestDTO(cnpj, "Empresa Teste Ltda", "Empresa Teste", null,
                LegalNature.LTDA, TaxRegime.SIMPLES_NACIONAL, CompanySize.ME, "85801-000",
                "Avenida Brasil", "123", null, "Centro", "Cascavel", "PR",
                "(45) 3030-1234", "contato@example.com", true, businessType);
    }
}
