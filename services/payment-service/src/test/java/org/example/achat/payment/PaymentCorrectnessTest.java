package org.example.achat.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.achat.payment.api.dto.InvoiceEligibilityResponse;
import org.example.achat.payment.api.dto.InvoiceTotalResponse;
import org.example.achat.payment.infrastructure.client.InvoiceClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Runtime checks for the payment correctness rules: idempotent creates,
 * outstanding-balance caps, soft reversal and reconciliation that excludes
 * reversed settlements and archived invoices.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "CONFIG_SERVER_IMPORT=optional:configserver:http://localhost:8888",
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:payment_correctness;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
class PaymentCorrectnessTest {

    @MockitoBean
    private InvoiceClient invoiceClient;

    @Autowired
    private Environment environment;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void replaysTheSameIdempotencyKeyAndRejectsAReusedKeyWithAnotherPayload() throws Exception {
        when(invoiceClient.getPaymentEligibility(21L))
                .thenReturn(new InvoiceEligibilityResponse(21L, true, null, 100f));
        String body = """
                {"montantPaye":10,"montantRestant":90,"payee":false,
                 "dateReglement":"2026-07-01","factureId":21}
                """;

        HttpResponse<String> created = request("POST", "/reglements", body,
                Map.of("Idempotency-Key", "settle-21"));
        assertThat(created.statusCode()).isEqualTo(201);
        long settlementId = objectMapper.readTree(created.body()).get("idReglement").asLong();

        HttpResponse<String> replay = request("POST", "/reglements", body,
                Map.of("Idempotency-Key", "settle-21"));
        assertThat(replay.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(replay.body()).get("idReglement").asLong())
                .isEqualTo(settlementId);

        HttpResponse<String> conflicting = request("POST", "/reglements", """
                        {"montantPaye":11,"montantRestant":89,"payee":false,
                         "dateReglement":"2026-07-01","factureId":21}
                        """,
                Map.of("Idempotency-Key", "settle-21"));
        assertThat(conflicting.statusCode()).isEqualTo(409);
        assertThat(objectMapper.readTree(conflicting.body()).get("detail").asText())
                .contains("Idempotency-Key");

        JsonNode invoiceSettlements = objectMapper.readTree(request(
                "GET", "/reglements/facture/21", null).body());
        assertThat(invoiceSettlements.size()).isEqualTo(1);
    }

    @Test
    void rejectsSettlementsThatExceedTheOutstandingInvoiceBalance() throws Exception {
        when(invoiceClient.getPaymentEligibility(22L))
                .thenReturn(new InvoiceEligibilityResponse(22L, true, null, 20f));

        HttpResponse<String> tooLarge = request("POST", "/reglements", """
                {"montantPaye":15,"montantRestant":10,"payee":false,
                 "dateReglement":"2026-08-01","factureId":22}
                """);
        assertThat(tooLarge.statusCode()).isEqualTo(409);
        assertThat(objectMapper.readTree(tooLarge.body()).get("detail").asText())
                .contains("outstanding invoice balance");

        assertThat(request("POST", "/reglements", """
                {"montantPaye":10,"montantRestant":5,"payee":false,
                 "dateReglement":"2026-08-01","factureId":22}
                """).statusCode()).isEqualTo(201);
        assertThat(request("POST", "/reglements", """
                {"montantPaye":10,"montantRestant":0,"payee":false,
                 "dateReglement":"2026-08-02","factureId":22}
                """).statusCode()).isEqualTo(201);

        HttpResponse<String> beyondBalance = request("POST", "/reglements", """
                {"montantPaye":0.01,"montantRestant":0,"payee":false,
                 "dateReglement":"2026-08-03","factureId":22}
                """);
        assertThat(beyondBalance.statusCode()).isEqualTo(409);
    }

    @Test
    void excludesArchivedInvoicesFromRevenueAndReconciliation() throws Exception {
        when(invoiceClient.getPaymentEligibility(24L))
                .thenReturn(new InvoiceEligibilityResponse(24L, true, null, 40f));
        when(invoiceClient.getInvoiceTotal(
                LocalDate.parse("2026-09-01"), LocalDate.parse("2026-09-30")))
                .thenReturn(new InvoiceTotalResponse(40f));

        assertThat(request("POST", "/reglements", """
                {"montantPaye":10,"montantRestant":30,"payee":false,
                 "dateReglement":"2026-09-01","factureId":24}
                """).statusCode()).isEqualTo(201);

        assertThat(Float.parseFloat(request("GET",
                "/reglements/revenue?startDate=2026-09-01&endDate=2026-09-30", null).body()))
                .isEqualTo(10f);

        when(invoiceClient.getPaymentEligibility(24L))
                .thenReturn(new InvoiceEligibilityResponse(24L, false, "INVOICE_ARCHIVED", 40f));

        assertThat(Float.parseFloat(request("GET",
                "/reglements/revenue?startDate=2026-09-01&endDate=2026-09-30", null).body()))
                .isZero();

        JsonNode report = objectMapper.readTree(request("GET",
                "/internal/v1/settlements/reconciliation"
                        + "?startDate=2026-09-01&endDate=2026-09-30", null).body());
        assertThat(report.get("invoiceTotal").floatValue()).isEqualTo(40f);
        assertThat(report.get("settledTotal").floatValue()).isZero();
        assertThat(report.get("outstandingTotal").floatValue()).isEqualTo(40f);
        assertThat(report.get("recoveryRate").floatValue()).isZero();
        assertThat(report.get("activeSettlements").asInt()).isEqualTo(1);
    }

    @Test
    void reconciliationSeparatesActiveAndReversedSettlements() throws Exception {
        when(invoiceClient.getPaymentEligibility(25L))
                .thenReturn(new InvoiceEligibilityResponse(25L, true, null, 100f));
        when(invoiceClient.getInvoiceTotal(
                LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-31")))
                .thenReturn(new InvoiceTotalResponse(100f));

        long keptId = objectMapper.readTree(request("POST", "/reglements", """
                {"montantPaye":40,"montantRestant":60,"payee":false,
                 "dateReglement":"2026-10-01","factureId":25}
                """).body()).get("idReglement").asLong();
        long reversedId = objectMapper.readTree(request("POST", "/reglements", """
                {"montantPaye":20,"montantRestant":40,"payee":false,
                 "dateReglement":"2026-10-02","factureId":25}
                """).body()).get("idReglement").asLong();
        assertThat(keptId).isNotEqualTo(reversedId);

        assertThat(request("DELETE", "/reglements/" + reversedId, null).statusCode())
                .isEqualTo(204);

        JsonNode report = objectMapper.readTree(request("GET",
                "/internal/v1/settlements/reconciliation"
                        + "?startDate=2026-10-01&endDate=2026-10-31", null).body());
        assertThat(report.get("invoiceTotal").floatValue()).isEqualTo(100f);
        assertThat(report.get("settledTotal").floatValue()).isEqualTo(40f);
        assertThat(report.get("outstandingTotal").floatValue()).isEqualTo(60f);
        assertThat(report.get("recoveryRate").floatValue()).isEqualTo(40f);
        assertThat(report.get("activeSettlements").asInt()).isEqualTo(1);
        assertThat(report.get("reversedSettlements").asInt()).isEqualTo(1);

        assertThat(request("PUT", "/reglements/" + reversedId, """
                {"montantPaye":20,"montantRestant":40,"payee":false,
                 "dateReglement":"2026-10-02","factureId":25}
                """).statusCode()).isEqualTo(409);
    }

    private HttpResponse<String> request(String method, String path, String body) throws Exception {
        return request(method, path, body, Map.of());
    }

    private HttpResponse<String> request(
            String method, String path, String body, Map<String, String> headers) throws Exception {
        int port = Integer.parseInt(environment.getProperty("local.server.port"));
        HttpRequest.Builder request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path));
        headers.forEach(request::header);
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
