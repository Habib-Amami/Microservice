package org.example.achat.payment.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runtime H2 tests disable Flyway, so this test applies the real V1+V2
 * migrations to MySQL and verifies the idempotency/status columns and the
 * unique idempotency index.
 */
@Testcontainers(disabledWithoutDocker = true)
class PaymentSchemaMigrationTest {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @Test
    void addsIdempotencyAndStatusColumnsWithAUniqueKey() throws Exception {
        Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();

        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO settlements
                        (montant_paye, montant_restant, payee, date_reglement,
                         invoice_id, idempotency_key)
                    VALUES (10.0, 15.0, FALSE, '2026-04-03', 22, 'key-1')
                    """);

            try (ResultSet row = statement.executeQuery("""
                    SELECT status, reversed_at, reversal_reason, idempotency_key
                    FROM settlements WHERE idempotency_key = 'key-1'""")) {
                row.next();
                assertThat(row.getString("status")).isEqualTo("ACTIVE");
                assertThat(row.getTimestamp("reversed_at")).isNull();
                assertThat(row.getString("reversal_reason")).isNull();
                assertThat(row.getString("idempotency_key")).isEqualTo("key-1");
            }

            boolean duplicateRejected = false;
            try {
                statement.executeUpdate("""
                        INSERT INTO settlements
                            (montant_paye, montant_restant, payee, date_reglement,
                             invoice_id, idempotency_key)
                        VALUES (1.0, 0.0, TRUE, '2026-04-04', 23, 'key-1')
                        """);
            } catch (SQLIntegrityConstraintViolationException expected) {
                duplicateRejected = true;
            }
            assertThat(duplicateRejected).isTrue();

            // Null idempotency keys must not collide with each other.
            statement.executeUpdate("""
                    INSERT INTO settlements
                        (montant_paye, montant_restant, payee, date_reglement, invoice_id)
                    VALUES (1.0, 0.0, TRUE, '2026-04-05', 24)
                    """);
            statement.executeUpdate("""
                    INSERT INTO settlements
                        (montant_paye, montant_restant, payee, date_reglement, invoice_id)
                    VALUES (1.0, 0.0, TRUE, '2026-04-06', 24)
                    """);
        }
    }
}
