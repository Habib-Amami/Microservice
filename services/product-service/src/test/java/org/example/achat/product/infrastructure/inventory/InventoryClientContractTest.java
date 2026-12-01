package org.example.achat.product.infrastructure.inventory;

import org.example.achat.product.api.dto.ProductResponse;
import org.example.achat.product.contract.StubHttpServer;
import org.example.achat.product.infrastructure.inventory.dto.StockResponse;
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
 * Consumer-side contract test for Product -> Inventory. Real Feign
 * encoding/decoding runs against a local HTTP stub.
 */
@SpringJUnitConfig(InventoryClientContractTest.TestConfig.class)
@TestPropertySource(properties = "eureka.client.enabled=false")
class InventoryClientContractTest {

    private static final StubHttpServer INVENTORY = StubHttpServer.start();

    @DynamicPropertySource
    static void inventoryUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.openfeign.client.config.productInventoryCreate.url", INVENTORY::url);
    }

    @AfterAll
    static void stopStub() {
        INVENTORY.close();
    }

    @Autowired
    private InventoryClient inventoryClient;

    @BeforeEach
    void clearRecordedRequests() {
        INVENTORY.clearRequests();
    }

    @Test
    void readsAStockUsingTheInventoryPathAndJsonNames() {
        INVENTORY.respond("GET", "/stocks/3", 200, """
                {"idStock":3,"libelleStock":"Main warehouse","qte":20,"qteMin":5}
                """);

        StockResponse stock = inventoryClient.getStock(3L);

        assertThat(stock).isEqualTo(new StockResponse(3L, "Main warehouse", 20, 5));
        StubHttpServer.Request request = INVENTORY.onlyRequest();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/stocks/3");
    }

    @Test
    void assignsAProductAndForwardsTheIdempotencyKey() {
        INVENTORY.respond("PUT", "/produits/11/stock/3", 200, """
                {"idProduit":11,"codeProduit":"P-11","libelleProduit":"Paper",
                 "prix":2.5,"stockId":3,"categorieProduitId":4}
                """);

        ProductResponse product = inventoryClient.assignStock(11L, 3L, "key-1");

        assertThat(product).isEqualTo(new ProductResponse(11L, "P-11", "Paper", 2.5f, 3L, 4L));
        StubHttpServer.Request request = INVENTORY.onlyRequest();
        assertThat(request.method()).isEqualTo("PUT");
        assertThat(request.path()).isEqualTo("/produits/11/stock/3");
        assertThat(request.header("Idempotency-Key")).isEqualTo("key-1");
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            FlywayAutoConfiguration.class,

    })
    @EnableFeignClients(clients = InventoryClient.class)
    static class TestConfig {
    }
}
