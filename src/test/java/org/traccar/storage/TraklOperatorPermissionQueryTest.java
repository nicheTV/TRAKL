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
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class TraklOperatorPermissionQueryTest {

    private Connection connection;

    @BeforeEach
    public void setUp() throws Exception {
        String url = System.getenv("TRAKL_TEST_POSTGRES_URL");
        String username = System.getenv("TRAKL_TEST_POSTGRES_USER");
        String password = System.getenv("TRAKL_TEST_POSTGRES_PASSWORD");
        Assumptions.assumeTrue(url != null && username != null && password != null,
                "PostgreSQL integration test environment is not configured");

        connection = DriverManager.getConnection(url, username, password);
        String schema = "trakl_operator_" + UUID.randomUUID().toString().replace("-", "");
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
            statement.execute("INSERT INTO tc_user_device (userId, deviceId) VALUES (7, 900)");
            statement.execute("INSERT INTO trakl_customers (id, customer_type, status) "
                    + "VALUES (100, 'FLEET', 'ACTIVE')");
            statement.execute("INSERT INTO trakl_memberships (customer_id, traccar_user_id, role, status) "
                    + "VALUES (100, 7, 'FLEET_OPERATOR', 'ACTIVE')");
            statement.execute("INSERT INTO trakl_entitlements (customer_id, product_code, status, starts_at, "
                    + "ends_at, vehicle_limit) VALUES (100, 'FLEET_OPERATOR_SERVICE', 'ACTIVE', "
                    + "CURRENT_TIMESTAMP, NULL, 2)");
            statement.execute("INSERT INTO trakl_customer_resources (customer_id, resource_type, device_id, status) "
                    + "VALUES (100, 'DEVICE', 101, 'ACTIVE'), (100, 'DEVICE', 102, 'ACTIVE')");
        }
    }

    @AfterEach
    public void tearDown() throws SQLException {
        if (connection != null) {
            connection.close();
        }
    }

    @Test
    public void activeOperatorSeesOnlyCoveredFleetDevicesAndNotLegacyGrants() throws Exception {
        assertEquals(List.of(7L, 7L, 7L), TraklOperatorPermissionQuery.additionalConditionVariables(
                new Condition.Permission(User.class, 7, Device.class)));
        assertEquals(List.of(101, 102), queryVisibleDeviceIds());
    }

    @Test
    public void revokedOperatorCannotFallBackToLegacyTraccarPermissions() throws Exception {
        execute("UPDATE trakl_memberships SET status = 'REVOKED' WHERE traccar_user_id = 7");
        assertEquals(List.of(), queryVisibleDeviceIds());
    }

    @Test
    public void ambiguousActiveMembershipsDenyAllFleetDevices() throws Exception {
        execute("INSERT INTO trakl_memberships (customer_id, traccar_user_id, role, status) "
                + "VALUES (200, 7, 'FLEET_OPERATOR', 'ACTIVE')");
        assertEquals(List.of(), queryVisibleDeviceIds());
    }

    @Test
    public void expiredOperatorServiceDeniesAllFleetDevices() throws Exception {
        execute("UPDATE trakl_entitlements SET starts_at = TIMESTAMP '2099-01-01 00:00:00'");
        assertEquals(List.of(), queryVisibleDeviceIds());
    }

    @Test
    public void insufficientCoveredVehicleAllowanceDeniesAllFleetDevices() throws Exception {
        execute("UPDATE trakl_entitlements SET vehicle_limit = 1");
        assertEquals(List.of(), queryVisibleDeviceIds());
    }

    private List<Integer> queryVisibleDeviceIds() throws Exception {
        Condition.Permission condition = new Condition.Permission(User.class, 7, Device.class);
        String sql = TraklOperatorPermissionQuery.apply(
                "SELECT deviceId FROM tc_user_device WHERE userId = ?", condition);
        List<Object> values = new ArrayList<>();
        values.add(condition.getOwnerId());
        values.addAll(TraklOperatorPermissionQuery.additionalConditionVariables(condition));
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.size(); i++) {
                statement.setObject(i + 1, values.get(i));
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                List<Integer> ids = new ArrayList<>();
                while (resultSet.next()) {
                    ids.add(resultSet.getInt(1));
                }
                return ids.stream().sorted().toList();
            } catch (SQLException e) {
                throw new AssertionError("Operator permission SQL failed (SQLState=" + e.getSQLState()
                        + ", message=" + e.getMessage() + "): " + sql, e);
            }
        }
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

}
