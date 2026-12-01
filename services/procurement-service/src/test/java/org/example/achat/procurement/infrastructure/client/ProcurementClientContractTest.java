package org.example.achat.procurement.infrastructure.client;

import org.example.achat.procurement.ProcurementServiceApplication;
import org.example.achat.procurement.api.dto.OperatorReferenceResponse;
import org.example.achat.procurement.api.dto.ProductResponse;
import org.example.achat.procurement.api.dto.SupplierReferenceResponse;
import org.example.achat.procurement.contract.StubHttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Consumer-side contract tests for Procurement -> Product, Supplier and User.
 * Real Feign encoding/decoding runs against a local HTTP stub.
 */
@SpringBootTest(
        classes = ProcurementServiceApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "CONFIG_SERVER_IMPORT=optional:configserver:http://localhost:8888",
                "eureka.client.enabled=false",
                "spring.datasource.url=jdbc:h2:mem:procurement_contract;DB_CLOSE_DELAY=-1;MODE=MySQL",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.flyway.enabled=false"
        })
class ProcurementClientContractTest {

    private static final StubHttpServer PEERS = StubHttpServer.start();

    @DynamicPropertySource
    static void peerUrls(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.openfeign.client.config.product-service.url", PEERS::url);
        registry.add("spring.cloud.openfeign.client.config.supplier-service.url", PEERS::url);
        registry.add("spring.cloud.openfeign.client.config.user-service.url", PEERS::url);
    }

    @AfterAll
    static void stopStub() {
        PEERS.close();
    }

    @Autowired
    private ProductClient productClient;

    @Autowired
    private SupplierClient supplierClient;

    @Autowired
    private OperatorClient operatorClient;

    @BeforeEach
    void clearRecordedRequests() {
        PEERS.clearRequests();
    }

    @Test
    void readsAProductUsingTheCatalogPathAndLegacyJsonNames() {
        PEERS.respond("GET", "/produits/42", 200, """
                {"idProduit":42,"codeProduit":"P-42","libelleProduit":"Product",
                 "prix":5.0,"stockId":3,"categorieProduitId":2}
                """);

        ProductResponse product = productClient.findProduct(42L);

        assertThat(product).isEqualTo(new ProductResponse(42L, "P-42", "Product", 5.0f, 3L, 2L));
        StubHttpServer.Request request = PEERS.onlyRequest();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/produits/42");
    }

    @Test
    void readsASupplierReferenceFromTheInternalEndpoint() {
        PEERS.respond("GET", "/internal/v1/suppliers/7", 200, """
                {"supplierId":7,"code":"S-7","label":"Supplier"}
                """);

        SupplierReferenceResponse supplier = supplierClient.findSupplier(7L);

        assertThat(supplier).isEqualTo(new SupplierReferenceResponse(7L, "S-7", "Supplier"));
        assertThat(PEERS.onlyRequest().path()).isEqualTo("/internal/v1/suppliers/7");
    }

    @Test
    void readsAnOperatorReferenceFromTheInternalEndpoint() {
        PEERS.respond("GET", "/internal/v1/operators/3", 200, """
                {"operatorId":3,"nom":"Doe","prenom":"Jane"}
                """);

        OperatorReferenceResponse operator = operatorClient.findOperator(3L);

        assertThat(operator).isEqualTo(new OperatorReferenceResponse(3L, "Doe", "Jane"));
        assertThat(PEERS.onlyRequest().path()).isEqualTo("/internal/v1/operators/3");
    }
}
