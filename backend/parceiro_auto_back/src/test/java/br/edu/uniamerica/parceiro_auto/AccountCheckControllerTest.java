package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.AccountCheckController;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.ReconcileResultDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.planning.StatementResultDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.exception.ResourceNotFoundException;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import br.edu.uniamerica.parceiro_auto.service.ReconciliationService;
import br.edu.uniamerica.parceiro_auto.service.StatementService;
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

@WebMvcTest(AccountCheckController.class)
@AutoConfigureMockMvc(addFilters = false)
class AccountCheckControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean ReconciliationService reconciliation;
    @MockitoBean StatementService statement;
    @MockitoBean CompanyAccessService access;

    private final Company company = new Company();

    @Test
    void reconcilesAndMatchesTheStatementOfTheAccount() throws Exception {
        when(access.requireCompany(7L)).thenReturn(company);
        when(reconciliation.reconcile(company, 3L, new BigDecimal("100.00"))).thenReturn(new ReconcileResultDTO(3L,
                new BigDecimal("80.00"), new BigDecimal("100.00"), new BigDecimal("20.00"), List.of()));
        when(statement.match(company, 3L, "x")).thenReturn(new StatementResultDTO(3L, 0, 0, List.of()));

        mvc.perform(post("/api/account-check/company/7/accounts/3/reconcile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"realBalance\":100.00}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dados.difference").value(20.00));
        mvc.perform(post("/api/account-check/company/7/accounts/3/statement").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"x\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dados.bankAccountId").value(3));
    }

    @Test
    void accountOfAnotherCompanyIsNotFoundAndBlankStatementIsRejected() throws Exception {
        when(access.requireCompany(7L)).thenReturn(company);
        when(reconciliation.reconcile(any(), eq(9L), any())).thenThrow(new ResourceNotFoundException("Conta"));

        mvc.perform(post("/api/account-check/company/7/accounts/9/reconcile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"realBalance\":1}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/account-check/company/7/accounts/3/statement").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\" \"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(statement);
    }
}
