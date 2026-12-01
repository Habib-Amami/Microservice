package org.example.achat.procurement.api;

import org.example.achat.procurement.api.dto.InvoicePaymentEligibilityResponse;
import org.example.achat.procurement.api.dto.InvoiceTotalResponse;
import org.example.achat.procurement.application.InvoiceNotFoundException;
import org.example.achat.procurement.application.InvoiceQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

/**
 * Provider-side contract test for the internal endpoints consumed by
 * payment-service. It locks the path, ISO date parsing and JSON field names.
 */
class InternalInvoiceApiContractTest {

    private final InvoiceQueryService queries = mock(InvoiceQueryService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = standaloneSetup(new InternalInvoiceController(queries))
                .setControllerAdvice(new ProcurementExceptionHandler())
                .build();
    }

    @Test
    void exposesPaymentEligibilityForAnEligibleInvoice() throws Exception {
        when(queries.paymentEligibility(9L))
                .thenReturn(new InvoicePaymentEligibilityResponse(9L, true, null, 25.5f));

        mockMvc.perform(get("/internal/v1/invoices/9/payment-eligibility"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceId").value(9))
                .andExpect(jsonPath("$.eligible").value(true))
                .andExpect(jsonPath("$.invoiceTotal").value(25.5))
                .andExpect(content().string(containsString("\"reasonCode\":null")));
    }

    @Test
    void exposesTheReasonCodeForAnArchivedInvoice() throws Exception {
        when(queries.paymentEligibility(9L))
                .thenReturn(new InvoicePaymentEligibilityResponse(9L, false, "INVOICE_ARCHIVED", 25.5f));

        mockMvc.perform(get("/internal/v1/invoices/9/payment-eligibility"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false))
                .andExpect(jsonPath("$.reasonCode").value("INVOICE_ARCHIVED"));
    }

    @Test
    void parsesIsoDateQueryParametersAndReturnsTheInvoiceTotal() throws Exception {
        when(queries.totalForPaymentReporting(
                LocalDate.parse("2026-06-01"), LocalDate.parse("2026-06-30")))
                .thenReturn(new InvoiceTotalResponse(25.5f));

        mockMvc.perform(get("/internal/v1/invoices/total")
                        .param("startDate", "2026-06-01")
                        .param("endDate", "2026-06-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(25.5));

        verify(queries).totalForPaymentReporting(
                LocalDate.parse("2026-06-01"), LocalDate.parse("2026-06-30"));
    }

    @Test
    void mapsAnUnknownInvoiceToNotFound() throws Exception {
        when(queries.paymentEligibility(404L)).thenThrow(new InvoiceNotFoundException(404L));

        mockMvc.perform(get("/internal/v1/invoices/404/payment-eligibility"))
                .andExpect(status().isNotFound());
    }
}
