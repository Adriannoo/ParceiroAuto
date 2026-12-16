package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.QuickEntryController;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.QuickEntryDraftDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionMethod;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import br.edu.uniamerica.parceiro_auto.service.QuickEntryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(QuickEntryController.class)
@AutoConfigureMockMvc(addFilters = false)
class QuickEntryControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean QuickEntryService service;
    @MockitoBean CompanyAccessService access;

    @Test
    void returnsTheDraftAndRejectsBlankText() throws Exception {
        Company company = new Company();
        when(access.requireCompany(7L)).thenReturn(company);
        when(service.parse(company, "gasolina 120")).thenReturn(new QuickEntryDraftDTO("Gasolina",
                new BigDecimal("120"), LocalDate.of(2026, 12, 16), TransactionType.SAIDA, TransactionMethod.PIX,
                1L, "Sicoob", 10L, "Combustivel", List.of()));

        mvc.perform(post("/api/quick-entry/company/7/parse").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"gasolina 120\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dados.categoryName").value("Combustivel"));
        mvc.perform(post("/api/quick-entry/company/7/parse").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"\"}"))
                .andExpect(status().isBadRequest());
        verify(service, times(1)).parse(any(), any());
    }
}
