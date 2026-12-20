package org.traccar.trakl.domain;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class TraklOperatorAccessGuardTest {

    private Connection connection;
    private TraklOperatorAccessGuard guard;
    private String schema;

    @BeforeEach
    public void setUp() throws Exception {
        String url = System.getenv("TRAKL_TEST_POSTGRES_URL");
        String username = System.getenv("TRAKL_TEST_POSTGRES_USER");
        String password = System.getenv("TRAKL_TEST_POSTGRES_PASSWORD");
        Assumptions.assumeTrue(url != null && username != null && password != null,
                "PostgreSQL integration test environment is not configured");

        schema = "trakl_operator_guard_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection adminConnection = DriverManager.getConnection(url, username, password);
                Statement statement = adminConnection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
        }

        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema);
        dataSource.setUser(username);
        dataSource.setPassword(password);
        connection = dataSource.getConnection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE trakl_memberships (traccar_user_id INT, role VARCHAR(32), status VARCHAR(24))");
            statement.execute("INSERT INTO trakl_memberships VALUES "
                    + "(7, 'FLEET_OPERATOR', 'ACTIVE'), (8, 'FLEET_OPERATOR', 'REVOKED'), "
                    + "(9, 'FLEET_OWNER', 'ACTIVE')");
        }
        guard = new TraklOperatorAccessGuard(dataSource);
    }

    @AfterEach
    public void tearDown() throws SQLException {
        if (connection != null) {
            connection.close();
        }
        if (schema != null) {
            try (Connection adminConnection = DriverManager.getConnection(
                    System.getenv("TRAKL_TEST_POSTGRES_URL"),
                    System.getenv("TRAKL_TEST_POSTGRES_USER"),
                    System.getenv("TRAKL_TEST_POSTGRES_PASSWORD"));
                    Statement statement = adminConnection.createStatement()) {
                statement.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }


    @Test
    public void batchLookupIncludesHistoricalOperatorsOnly() {
        assertEquals(Set.of(7L, 8L), guard.getFleetOperatorUserIds(List.of(7L, 8L, 9L, 0L)));
    }

    @Test
    public void activeAndRevokedOperatorsRemainReadOnly() {
        assertThrows(SecurityException.class, () -> guard.checkWriteAllowed(7));
        assertThrows(SecurityException.class, () -> guard.checkWriteAllowed(8));
    }

    @Test
    public void nonOperatorAndUnauthenticatedIdsAreNotBlockedByOperatorGuard() {
        assertDoesNotThrow(() -> guard.checkWriteAllowed(9));
        assertDoesNotThrow(() -> guard.checkWriteAllowed(0));
    }

}
