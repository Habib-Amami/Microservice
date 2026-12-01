package org.example.achat.inventory.infrastructure.product;

import org.example.achat.inventory.contract.StubHttpServer;
import org.example.achat.inventory.infrastructure.product.dto.ProductResponse;
import org.example.achat.inventory.infrastructure.product.dto.StockAssignmentRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Consumer-side contract tests for Inventory -> Product. Both the product
 * lookup and the stock projection push are exercised with real Feign
 * encoding/decoding against a local HTTP stub.
 */
@SpringJUnitConfig(InventoryProductClientContractTest.TestConfig.class)
@TestPropertySource(properties = "eureka.client.enabled=false")
class InventoryProductClientContractTest {

    private static final StubHttpServer PRODUCT = StubHttpServer.start();

    @DynamicPropertySource
    static void productUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.openfeign.client.config.product-service.url", PRODUCT::url);
        registry.add("spring.cloud.openfeign.client.config.productStockProjection.url", PRODUCT::url);
    }

    @AfterAll
    static void stopStub() {
        PRODUCT.close();
    }

    @Autowired
    private ProductClient productClient;

    @Autowired
    private ProductStockProjectionClient projectionClient;

    @BeforeEach
    void clearRecordedRequests() {
        PRODUCT.clearRequests();
    }

    @Test
    void readsAProductUsingTheCatalogPathAndLegacyJsonNames() {
        PRODUCT.respond("GET", "/produits/11", 200, """
                {"idProduit":11,"codeProduit":"P-11","libelleProduit":"Paper",
                 "prix":2.5,"stockId":3,"categorieProduitId":4}
                """);

        ProductResponse product = productClient.getProduct(11L);

        assertThat(product).isEqualTo(new ProductResponse(11L, "P-11", "Paper", 2.5f, 3L, 4L));
        StubHttpServer.Request request = PRODUCT.onlyRequest();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/produits/11");
    }

    @Test
    void pushesTheStockProjectionToTheInternalProductEndpoint() {
        PRODUCT.respond("PUT", "/internal/v1/products/11/stock", 200, """
                {"idProduit":11,"codeProduit":"P-11","libelleProduit":"Paper",
                 "prix":2.5,"stockId":3,"categorieProduitId":4}
                """);

        projectionClient.assignStock(11L, new StockAssignmentRequest(3L));

        StubHttpServer.Request request = PRODUCT.onlyRequest();
        assertThat(request.method()).isEqualTo("PUT");
        assertThat(request.path()).isEqualTo("/internal/v1/products/11/stock");
        assertThat(request.header("Content-Type")).startsWith("application/json");
        assertThat(request.body()).isEqualTo("{\"stockId\":3}");
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            FlywayAutoConfiguration.class,

    })
    @EnableFeignClients(clients = {ProductClient.class, ProductStockProjectionClient.class})
    static class TestConfig {
    }
}
