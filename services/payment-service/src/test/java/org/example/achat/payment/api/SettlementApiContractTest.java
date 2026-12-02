package org.example.achat.payment.api;

import org.example.achat.payment.api.dto.ReconciliationResponse;
import org.example.achat.payment.api.dto.SettlementRequest;
import org.example.achat.payment.api.dto.SettlementResponse;
import org.example.achat.payment.application.SettlementApplicationService;
import org.example.achat.payment.application.SettlementConflictException;
import org.example.achat.payment.application.SettlementNotFoundException;
import org.example.achat.payment.application.SettlementWriteResult;
import org.example.achat.payment.domain.SettlementStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class SettlementApiContractTest {

    private final SettlementApplicationService service = mock(SettlementApplicationService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = standaloneSetup(
                new SettlementController(service),
                new InternalSettlementController(service),
                new RecoveryRateController(service))
                .setControllerAdvice(new SettlementExceptionHandler())
                .build();
    }

    @Test
    void listsAndGetsSettlementUsingLegacyFieldNames() throws Exception {
        SettlementResponse settlement = new SettlementResponse(
                7L, 15.5f, 4.5f, false, LocalDate.parse("2026-04-03"), 22L,
                SettlementStatus.ACTIVE, null, null);
        when(service.findAll(false)).thenReturn(List.of(settlement));
        when(service.findById(7L)).thenReturn(settlement);
        when(service.findByInvoice(22L, false)).thenReturn(List.of(settlement));

        mockMvc.perform(get("/reglements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idReglement").value(7))
                .andExpect(jsonPath("$[0].factureId").value(22))
                .andExpect(jsonPath("$[0].dateReglement").value("2026-04-03"))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));

        mockMvc.perform(get("/reglements/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.montantPaye").value(15.5));

        mockMvc.perform(get("/reglements/facture/22"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].factureId").value(22));
    }

    @Test
    void includesReversedSettlementsOnlyWhenRequested() throws Exception {
        when(service.findAll(true)).thenReturn(List.of());

        mockMvc.perform(get("/reglements").param("includeReversed", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        verify(service).findAll(true);
    }

    @Test
    void validatesNewScalarInvoiceReferenceAndRetainsRevenueContract() throws Exception {
        mockMvc.perform(post("/reglements")
                        .contentType("application/json")
                        .content("""
                                {"montantPaye":1,"montantRestant":0,"payee":true,"dateReglement":"2026-04-03"}
                                """))
                .andExpect(status().isBadRequest());

        when(service.getRevenue(LocalDate.parse("2026-04-01"), LocalDate.parse("2026-04-30")))
                .thenReturn(15.5f);
        mockMvc.perform(get("/reglements/revenue")
                        .param("startDate", "2026-04-01")
                        .param("endDate", "2026-04-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(15.5));
    }

    @Test
    void forwardsTheIdempotencyKeyAndReturnsOkOnReplay() throws Exception {
        SettlementResponse settlement = new SettlementResponse(
                7L, 10f, 15f, false, LocalDate.parse("2026-04-03"), 22L,
                SettlementStatus.ACTIVE, null, null);
        when(service.create(any(SettlementRequest.class), eq("settle-1")))
                .thenReturn(new SettlementWriteResult(true, settlement));

        mockMvc.perform(post("/reglements")
                        .header("Idempotency-Key", "settle-1")
                        .contentType("application/json")
                        .content("""
                                {"montantPaye":10,"montantRestant":15,"payee":false,
                                 "dateReglement":"2026-04-03","factureId":22}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idReglement").value(7));

        when(service.create(any(SettlementRequest.class), eq("settle-1")))
                .thenReturn(new SettlementWriteResult(false, settlement));

        mockMvc.perform(post("/reglements")
                        .header("Idempotency-Key", "settle-1")
                        .contentType("application/json")
                        .content("""
                                {"montantPaye":10,"montantRestant":15,"payee":false,
                                 "dateReglement":"2026-04-03","factureId":22}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idReglement").value(7));
    }

    @Test
    void reversesOnDeleteAndMapsStateConflicts() throws Exception {
        mockMvc.perform(delete("/reglements/7"))
                .andExpect(status().isNoContent());
        verify(service).reverse(7L);

        doThrow(new SettlementConflictException("Settlement is already reversed"))
                .when(service).reverse(8L);
        mockMvc.perform(delete("/reglements/8"))
                .andExpect(status().isConflict());
    }

    @Test
    void returnsNotFoundAndValidatesDateOrder() throws Exception {
        when(service.findById(99L)).thenThrow(new SettlementNotFoundException(99L));
        mockMvc.perform(get("/reglements/99"))
                .andExpect(status().isNotFound());

        when(service.getRevenue(LocalDate.parse("2026-05-01"), LocalDate.parse("2026-04-01")))
                .thenThrow(new IllegalArgumentException("Start date must be before or equal to end date"));
        mockMvc.perform(get("/reglements/revenue")
                        .param("startDate", "2026-05-01")
                        .param("endDate", "2026-04-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void preservesLegacyRecoveryRatePath() throws Exception {
        when(service.getRecoveryRate(LocalDate.parse("2026-04-01"), LocalDate.parse("2026-04-30")))
                .thenReturn(75.0f);
        mockMvc.perform(get("/facture/pourcentageRecouvrement/2026-04-01/2026-04-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(75.0));
    }

    @Test
    void exposesReconciliationForReporting() throws Exception {
        when(service.getReconciliation(
                LocalDate.parse("2026-04-01"), LocalDate.parse("2026-04-30")))
                .thenReturn(new ReconciliationResponse(
                        LocalDate.parse("2026-04-01"),
                        LocalDate.parse("2026-04-30"),
                        100f,
                        75f,
                        25f,
                        75f,
                        3,
                        1));

        mockMvc.perform(get("/internal/v1/settlements/reconciliation")
                        .param("startDate", "2026-04-01")
                        .param("endDate", "2026-04-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceTotal").value(100.0))
                .andExpect(jsonPath("$.settledTotal").value(75.0))
                .andExpect(jsonPath("$.outstandingTotal").value(25.0))
                .andExpect(jsonPath("$.recoveryRate").value(75.0))
                .andExpect(jsonPath("$.activeSettlements").value(3))
                .andExpect(jsonPath("$.reversedSettlements").value(1));
    }

    @Test
    void exposesPublicReconciliationForTheUi() throws Exception {
        when(service.getReconciliation(
                LocalDate.parse("2026-04-01"), LocalDate.parse("2026-04-30")))
                .thenReturn(new ReconciliationResponse(
                        LocalDate.parse("2026-04-01"),
                        LocalDate.parse("2026-04-30"),
                        100f,
                        75f,
                        25f,
                        75f,
                        3,
                        1));

        mockMvc.perform(get("/reglements/reconciliation")
                        .param("startDate", "2026-04-01")
                        .param("endDate", "2026-04-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceTotal").value(100.0))
                .andExpect(jsonPath("$.settledTotal").value(75.0))
                .andExpect(jsonPath("$.activeSettlements").value(3));
    }
}
