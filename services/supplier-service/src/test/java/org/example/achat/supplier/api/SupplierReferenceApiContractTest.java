package org.example.achat.supplier.api;

import org.example.achat.supplier.api.dto.SupplierReferenceResponse;
import org.example.achat.supplier.application.SupplierApplicationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

/**
 * Provider-side contract test for the internal supplier reference consumed by
 * procurement-service.
 */
class SupplierReferenceApiContractTest {

    private final SupplierApplicationService service = mock(SupplierApplicationService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = standaloneSetup(new SupplierReferenceController(service)).build();
    }

    @Test
    void exposesTheSupplierReferenceShapeUsedByProcurement() throws Exception {
        when(service.findReference(7L))
                .thenReturn(new SupplierReferenceResponse(7L, "S-7", "Supplier"));

        mockMvc.perform(get("/internal/v1/suppliers/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.supplierId").value(7))
                .andExpect(jsonPath("$.code").value("S-7"))
                .andExpect(jsonPath("$.label").value("Supplier"));
    }
}
