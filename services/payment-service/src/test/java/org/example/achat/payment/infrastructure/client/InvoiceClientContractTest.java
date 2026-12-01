package org.example.achat.payment.infrastructure.client;

import feign.FeignException;
import org.example.achat.payment.api.dto.InvoiceEligibilityResponse;
import org.example.achat.payment.api.dto.InvoiceTotalResponse;
import org.example.achat.payment.contract.StubHttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.netflix.eureka.EurekaClientAutoConfiguration;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Consumer-side contract test for Payment -> Procurement. It uses the real
 * Feign encoder/decoder and ISO date formatter against a local HTTP stub, so
 * path, query, JSON field and status drift is caught without a live stack.
 */
@SpringBootTest(
        classes = InvoiceClientContractTest.TestConfig.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "CONFIG_SERVER_IMPORT=optional:configserver:http://localhost:8888",
                "spring.cloud.config.enabled=false",
                "eureka.client.enabled=false",
                "management.endpoint.health.group.readiness.include=readinessState"
        })
class InvoiceClientContractTest {

    private static final StubHttpServer PROCUREMENT = StubHttpServer.start();

    @DynamicPropertySource
    static void procurementUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.openfeign.client.config.procurement-service.url", PROCUREMENT::url);
    }

    @AfterAll
    static void stopStub() {
        PROCUREMENT.close();
    }

    @Autowired
    private InvoiceClient invoiceClient;

    @BeforeEach
    void clearRecordedRequests() {
        PROCUREMENT.clearRequests();
    }

    @Test
    void readsPaymentEligibilityUsingTheProcurementPathAndJsonNames() {
        PROCUREMENT.respond("GET", "/internal/v1/invoices/9/payment-eligibility", 200, """
                {"invoiceId":9,"eligible":true,"reasonCode":null,"invoiceTotal":25.5}
                """);

        InvoiceEligibilityResponse response = invoiceClient.getPaymentEligibility(9L);

        assertThat(response).isEqualTo(new InvoiceEligibilityResponse(9L, true, null, 25.5f));
        StubHttpServer.Request request = PROCUREMENT.onlyRequest();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/internal/v1/invoices/9/payment-eligibility");
        assertThat(request.query()).isNull();
    }

    @Test
    void sendsIsoDatesAndReadsTheInvoiceTotal() {
        PROCUREMENT.respond("GET", "/internal/v1/invoices/total", 200, """
                {"total":25.5}
                """);

        InvoiceTotalResponse response = invoiceClient.getInvoiceTotal(
                LocalDate.parse("2026-06-01"), LocalDate.parse("2026-06-30"));

        assertThat(response.total()).isEqualTo(25.5f);
        StubHttpServer.Request request = PROCUREMENT.onlyRequest();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/internal/v1/invoices/total");
        assertThat(request.query()).isEqualTo("startDate=2026-06-01&endDate=2026-06-30");
    }

    @Test
    void surfacesAProvider404AsFeignNotFound() {
        PROCUREMENT.respond("GET", "/internal/v1/invoices/404/payment-eligibility", 404, """
                {"detail":"Invoice not found"}
                """);

        assertThatThrownBy(() -> invoiceClient.getPaymentEligibility(404L))
                .isInstanceOf(FeignException.NotFound.class);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            FlywayAutoConfiguration.class,
            EurekaClientAutoConfiguration.class
    })
    @EnableFeignClients(clients = InvoiceClient.class)
    @Import(FeignDateFormatConfiguration.class)
    static class TestConfig {
    }
}
