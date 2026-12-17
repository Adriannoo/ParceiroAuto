package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.TaxSettingController;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.TaxSettingDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.enums.TaxMode;
import br.edu.uniamerica.parceiro_auto.exception.ForbiddenException;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import br.edu.uniamerica.parceiro_auto.service.TaxSettingService;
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
import java.time.YearMonth;

@WebMvcTest(TaxSettingController.class)
@AutoConfigureMockMvc(addFilters = false)
class TaxSettingControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean TaxSettingService service;
    @MockitoBean CompanyAccessService access;

    private final Company company = new Company();
    private final TaxSettingDTO saved = new TaxSettingDTO(true, TaxMode.FIXO, new BigDecimal("86.05"), 20, null);

    @Test
    void getsSavesAndMarksAsPaidAfterCheckingAccess() throws Exception {
        when(access.requireCompany(7L)).thenReturn(company);
        when(access.requireEditor(7L)).thenReturn(company);
        when(service.get(company)).thenReturn(saved);
        when(service.save(eq(company), any())).thenReturn(saved);
        when(service.markPaid(company, YearMonth.of(2026, 11)))
                .thenReturn(new TaxSettingDTO(true, TaxMode.FIXO, new BigDecimal("86.05"), 20, YearMonth.of(2026, 11)));

        mvc.perform(get("/api/tax-settings/company/7")).andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.mode").value("FIXO"));
        mvc.perform(put("/api/tax-settings/company/7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"FIXO\",\"amount\":86.05,\"dueDay\":20}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/tax-settings/company/7/paid?competence=2026-11"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dados.paidThrough").value("2026-11"));
    }

    @Test
    void invalidDueDayAndForbiddenCompanyNeverReachTheService() throws Exception {
        when(access.requireCompany(8L)).thenThrow(new ForbiddenException("Acesso negado"));

        mvc.perform(put("/api/tax-settings/company/7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"FIXO\",\"amount\":86.05,\"dueDay\":31}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/tax-settings/company/8")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
}
