package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.controller.CashForecastController;
import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.AccountForecastDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.forecast.GeneratedTransactionDTO;
import br.edu.uniamerica.parceiro_auto.entity.Company;
import br.edu.uniamerica.parceiro_auto.entity.enums.RecurrenceFrequency;
import br.edu.uniamerica.parceiro_auto.entity.enums.TransactionType;
import br.edu.uniamerica.parceiro_auto.exception.ForbiddenException;
import br.edu.uniamerica.parceiro_auto.service.CashForecastService;
import br.edu.uniamerica.parceiro_auto.service.CompanyAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CashForecastController.class)
@AutoConfigureMockMvc(addFilters = false) // seguranca coberta em UserAuthenticationTest
class CashForecastControllerTest {

    private static final Long COMPANY_ID = 7L;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CashForecastService service;

    @MockitoBean
    private CompanyAccessService accessService;

    private final Company company = new Company();

    @Test
    void returnsTheForecastAfterCheckingAccessWithNinetyDaysByDefault() throws Exception {
        when(accessService.requireCompany(COMPANY_ID)).thenReturn(company);
        when(service.forecast(company, 90)).thenReturn(List.of(new AccountForecastDTO(1L, "Sicoob", true,
                new BigDecimal("4860.00"), new BigDecimal("-1240.00"), LocalDate.of(2027, 1, 5),
                LocalDate.of(2027, 1, 5), List.of(), List.of())));

        mvc.perform(get("/api/cash-forecast/company/{id}", COMPANY_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dados[0].firstNegativeDate").value("2027-01-05"))
                .andExpect(jsonPath("$.dados[0].lowestBalance").value(-1240.00));
    }

    @Test
    void invalidHorizonReturnsBadRequest() throws Exception {
        when(accessService.requireCompany(COMPANY_ID)).thenReturn(company);
        when(service.forecast(company, 400))
                .thenThrow(new IllegalArgumentException("O horizonte da previsao deve ficar entre 1 e 365 dias"));

        mvc.perform(get("/api/cash-forecast/company/{id}?days=400", COMPANY_ID))
                .andExpect(status().isBadRequest());
    }

    @Test
    void forbiddenCompanyNeverReachesTheService() throws Exception {
        when(accessService.requireCompany(COMPANY_ID)).thenThrow(new ForbiddenException("Acesso negado a empresa"));

        mvc.perform(get("/api/cash-forecast/company/{id}", COMPANY_ID))
                .andExpect(status().isForbidden());
        verify(service, never()).forecast(any(), anyInt());
    }

    @Test
    void listsGeneratedTransactionsWithTheDaysClampedToNinety() throws Exception {
        when(accessService.requireCompany(COMPANY_ID)).thenReturn(company);
        when(service.recentGenerated(company, 90, 5)).thenReturn(List.of(new GeneratedTransactionDTO(42L,
                "Aluguel", TransactionType.SAIDA, new BigDecimal("3800.00"), LocalDate.of(2026, 12, 5),
                RecurrenceFrequency.MONTHLY)));

        mvc.perform(get("/api/cash-forecast/company/{id}/generated?days=500", COMPANY_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dados[0].transactionId").value(42))
                .andExpect(jsonPath("$.dados[0].frequency").value("MONTHLY"));
    }
}
