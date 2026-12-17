package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.BusinessTypeController;
import br.edu.uniamerica.parceiro_auto.entity.BusinessType;
import br.edu.uniamerica.parceiro_auto.entity.BusinessTypeCategory;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;
import br.edu.uniamerica.parceiro_auto.repository.BusinessTypeRepository;
import br.edu.uniamerica.parceiro_auto.service.BusinessTypeService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

// Escolha do tipo de negocio e a lista que o formulario da empresa mostra.
class BusinessTypeServiceTest {

    private final BusinessTypeRepository repository = mock(BusinessTypeRepository.class);
    private final BusinessTypeService service = new BusinessTypeService(repository);

    @Test
    void emptyChoiceFallsBackToGeneralAndCodeIgnoresCaseAndSpaces() {
        BusinessType general = type("GERAL", "Geral");
        BusinessType restaurant = type("RESTAURANTE", "Restaurante");
        when(repository.findByCodeAndActiveTrue("GERAL")).thenReturn(Optional.of(general));
        when(repository.findByCodeAndActiveTrue("RESTAURANTE")).thenReturn(Optional.of(restaurant));

        assertThat(service.resolve(null)).isSameAs(general);
        assertThat(service.resolve("  ")).isSameAs(general);
        assertThat(service.resolve(" restaurante ")).isSameAs(restaurant);
    }

    @Test
    void unknownCodeIsRefused() {
        when(repository.findByCodeAndActiveTrue("MARCIANO")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolve("marciano"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Tipo de negócio inválido.");
    }

    @Test
    void controllerListsActiveTypesWithTheirCategories() {
        BusinessType restaurant = type("RESTAURANTE", "Restaurante");
        BusinessTypeCategory sales = new BusinessTypeCategory();
        sales.setName("Vendas no salão");
        sales.setType(TransactionType.ENTRADA);
        restaurant.getCategories().add(sales);
        when(repository.findByActiveTrueOrderByPosition()).thenReturn(List.of(restaurant));

        var body = new BusinessTypeController(service).list().getBody();

        assertThat(body).isNotNull();
        assertThat(body.dados()).singleElement().satisfies(dto -> {
            assertThat(dto.code()).isEqualTo("RESTAURANTE");
            assertThat(dto.name()).isEqualTo("Restaurante");
            assertThat(dto.categories()).singleElement().satisfies(category -> {
                assertThat(category.name()).isEqualTo("Vendas no salão");
                assertThat(category.type()).isEqualTo(TransactionType.ENTRADA);
            });
        });
    }

    private static BusinessType type(String code, String name) {
        BusinessType type = new BusinessType();
        type.setCode(code);
        type.setName(name);
        return type;
    }
}
