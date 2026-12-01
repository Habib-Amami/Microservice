package org.example.achat.user.api;

import org.example.achat.user.api.dto.OperatorReferenceResponse;
import org.example.achat.user.application.OperatorApplicationService;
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
 * Provider-side contract test for the internal operator reference consumed by
 * procurement-service.
 */
class OperatorReferenceApiContractTest {

    private final OperatorApplicationService service = mock(OperatorApplicationService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = standaloneSetup(new OperatorReferenceController(service)).build();
    }

    @Test
    void exposesTheOperatorReferenceShapeUsedByProcurement() throws Exception {
        when(service.findReference(3L))
                .thenReturn(new OperatorReferenceResponse(3L, "Doe", "Jane"));

        mockMvc.perform(get("/internal/v1/operators/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatorId").value(3))
                .andExpect(jsonPath("$.nom").value("Doe"))
                .andExpect(jsonPath("$.prenom").value("Jane"));
    }
}
