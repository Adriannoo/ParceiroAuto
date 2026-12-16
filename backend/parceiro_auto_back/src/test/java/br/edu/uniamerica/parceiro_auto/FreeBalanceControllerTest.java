package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.FreeBalanceController;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.FreeBalanceDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.SpendAnswerDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import br.edu.uniamerica.parceiro_auto.service.FreeBalanceService;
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

@WebMvcTest(FreeBalanceController.class)
@AutoConfigureMockMvc(addFilters = false)
class FreeBalanceControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean FreeBalanceService service;
    @MockitoBean CompanyAccessService access;

    private final Company company = new Company();

    @Test
    void returnsTheFreeBalanceAndTheSpendingAnswer() throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 20);
        when(access.requireCompany(7L)).thenReturn(company);
        when(service.summary(company)).thenReturn(new FreeBalanceDTO(new BigDecimal("8760"), new BigDecimal("1920"),
                new BigDecimal("6840"), true, List.of(), new BigDecimal("410"), day));
        when(service.simulate(eq(company), any())).thenReturn(new SpendAnswerDTO(false, new BigDecimal("6000"), day,
                new BigDecimal("-2590"), day, day, LocalDate.of(2026, 12, 28)));

        mvc.perform(get("/api/free-balance/company/7")).andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.freeBalance").value(6840));
        mvc.perform(post("/api/free-balance/company/7/simulate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":6000,\"date\":\"2026-12-20\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.fits").value(false))
                .andExpect(jsonPath("$.dados.earliestFitDate").value("2026-12-28"));
    }

    @Test
    void spendingWithoutValueIsRejected() throws Exception {
        mvc.perform(post("/api/free-balance/company/7/simulate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-20\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
