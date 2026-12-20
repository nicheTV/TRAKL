package org.traccar.storage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.traccar.model.Device;
import org.traccar.model.User;
import org.traccar.storage.query.Condition;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Synthetic PostgreSQL query-plan diagnostic. This is not a production benchmark.
 */
public class TraklOperatorPermissionQueryPlanTest {

    private Connection connection;
    private String schema;

    @BeforeEach
    public void setUp() throws Exception {
        String url = System.getenv("TRAKL_TEST_POSTGRES_URL");
        String username = System.getenv("TRAKL_TEST_POSTGRES_USER");
        String password = System.getenv("TRAKL_TEST_POSTGRES_PASSWORD");
        Assumptions.assumeTrue(url != null && username != null && password != null,
                "PostgreSQL integration test environment is not configured");

        connection = DriverManager.getConnection(url, username, password);
        schema = "trakl_operator_plan_" + UUID.randomUUID().toString().replace("-", "");
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
            statement.execute("SET search_path TO " + schema);
            statement.execute("CREATE TABLE tc_user_device (userId INT, deviceId INT)");
            statement.execute("CREATE TABLE trakl_customers (id BIGINT, customer_type VARCHAR(16), status VARCHAR(24))");
            statement.execute("CREATE TABLE trakl_memberships (customer_id BIGINT, traccar_user_id INT, "
                    + "role VARCHAR(32), status VARCHAR(24))");
            statement.execute("CREATE TABLE trakl_customer_resources (customer_id BIGINT, "
                    + "resource_type VARCHAR(16), device_id INT, status VARCHAR(16))");
            statement.execute("CREATE TABLE trakl_entitlements (customer_id BIGINT, product_code VARCHAR(64), "
                    + "status VARCHAR(24), starts_at TIMESTAMP, ends_at TIMESTAMP, vehicle_limit INT)");

            statement.execute("CREATE INDEX idx_test_memberships_user ON trakl_memberships (traccar_user_id)");
            statement.execute("CREATE INDEX idx_test_memberships_customer_status "
                    + "ON trakl_memberships (customer_id, status)");
            statement.execute("CREATE INDEX idx_test_resources_customer_status "
                    + "ON trakl_customer_resources (customer_id, status)");
            statement.execute("CREATE INDEX idx_test_resources_active_device "
                    + "ON trakl_customer_resources (device_id) WHERE status = 'ACTIVE' AND device_id IS NOT NULL");
            statement.execute("CREATE INDEX idx_test_entitlements_customer_status "
                    + "ON trakl_entitlements (customer_id, status, starts_at, ends_at)");

            statement.execute("INSERT INTO trakl_customers VALUES (100, 'FLEET', 'ACTIVE')");
            statement.execute("INSERT INTO trakl_memberships VALUES (100, 7, 'FLEET_OPERATOR', 'ACTIVE')");
            statement.execute("INSERT INTO trakl_entitlements VALUES "
                    + "(100, 'FLEET_OPERATOR_SERVICE', 'ACTIVE', CURRENT_TIMESTAMP, NULL, 2)");
            statement.execute("INSERT INTO trakl_customer_resources VALUES "
                    + "(100, 'DEVICE', 101, 'ACTIVE'), (100, 'DEVICE', 102, 'ACTIVE')");

            statement.execute("INSERT INTO trakl_customers "
                    + "SELECT id, 'FLEET', 'ACTIVE' FROM generate_series(1000, 10999) AS generated(id)");
            statement.execute("INSERT INTO trakl_memberships "
                    + "SELECT id, 10000 + id, 'FLEET_OPERATOR', 'ACTIVE' "
                    + "FROM generate_series(1000, 10999) AS id");
            statement.execute("INSERT INTO trakl_entitlements "
                    + "SELECT id, 'FLEET_OPERATOR_SERVICE', 'ACTIVE', CURRENT_TIMESTAMP, NULL, 5 "
                    + "FROM generate_series(1000, 10999) AS id");
            statement.execute("INSERT INTO trakl_customer_resources "
                    + "SELECT customer_id, 'DEVICE', (customer_id * 10 + device_number)::INT, 'ACTIVE' "
                    + "FROM generate_series(1000, 10999) AS customers(customer_id) "
                    + "CROSS JOIN generate_series(1, 5) AS devices(device_number)");

            statement.execute("ANALYZE trakl_customers");
            statement.execute("ANALYZE trakl_memberships");
            statement.execute("ANALYZE trakl_customer_resources");
            statement.execute("ANALYZE trakl_entitlements");
            statement.execute("ANALYZE tc_user_device");
        }
    }

    @AfterEach
    public void tearDown() throws Exception {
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
    public void reportsPlanForRepresentativeFleetOperatorLookup() throws Exception {
        Condition.Permission condition = new Condition.Permission(User.class, 7, Device.class);
        String sql = TraklOperatorPermissionQuery.apply(
                "SELECT deviceId FROM tc_user_device WHERE userId = ?", condition);
        List<Object> values = new ArrayList<>();
        values.add(condition.getOwnerId());
        values.addAll(TraklOperatorPermissionQuery.additionalConditionVariables(condition));

        StringBuilder plan = new StringBuilder();
        try (PreparedStatement statement = connection.prepareStatement(
                "EXPLAIN (ANALYZE, BUFFERS, FORMAT TEXT) " + sql)) {
            for (int i = 0; i < values.size(); i++) {
                statement.setObject(i + 1, values.get(i));
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    plan.append(resultSet.getString(1)).append(System.lineSeparator());
                }
            }
        }

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.size(); i++) {
                statement.setObject(i + 1, values.get(i));
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                List<Integer> deviceIds = new ArrayList<>();
                while (resultSet.next()) {
                    deviceIds.add(resultSet.getInt(1));
                }
                assertEquals(List.of(101, 102), deviceIds.stream().sorted().toList());
            }
        }

        System.out.println("TRAKL operator permission plan dataset: 10,001 customers, "
                + "10,001 memberships, 50,002 active device resources, 10,001 entitlements.");
        System.out.println(plan);
        assertTrue(plan.toString().contains("Execution Time"));
    }

}
