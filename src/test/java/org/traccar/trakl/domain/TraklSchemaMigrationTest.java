package org.traccar.trakl.domain;

import liquibase.Contexts;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.resource.DirectoryResourceAccessor;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TraklSchemaMigrationTest {

    @Test
    public void appliesPostgresChangelogAndEnforcesTenantConstraints() throws Exception {
        String url = System.getenv("TRAKL_TEST_POSTGRES_URL");
        Assumptions.assumeTrue(url != null && !url.isBlank());

        String username = System.getenv("TRAKL_TEST_POSTGRES_USER");
        String password = System.getenv("TRAKL_TEST_POSTGRES_PASSWORD");
        Path changelogDirectory = Path.of("schema").toAbsolutePath();

        try (var resourceAccessor = new DirectoryResourceAccessor(changelogDirectory);
                Database database = DatabaseFactory.getInstance().openDatabase(
                        url, username, password, "org.postgresql.Driver",
                        null, null, null, resourceAccessor);
                Liquibase liquibase = new Liquibase("changelog-master.xml", resourceAccessor, database)) {
            liquibase.update(new Contexts());
        }

        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            assertTableExists(connection, "trakl_customers");
            assertTableExists(connection, "trakl_command_operations");

            long firstCustomerId = createCustomer(connection, "pg-test-customer-1");
            long secondCustomerId = createCustomer(connection, "pg-test-customer-2");
            int deviceId = createDevice(connection, "trakl-pg-test-device-1");
            long firstResourceId = createDeviceResource(connection, firstCustomerId, deviceId);

            assertThrows(SQLException.class,
                    () -> createDeviceResource(connection, secondCustomerId, deviceId));

            int userId = createUser(connection);
            long membershipId = createMembership(connection, firstCustomerId, userId);
            long secondResourceId = createDeviceResource(connection, secondCustomerId, createDevice(
                    connection, "trakl-pg-test-device-2"));

            assertThrows(SQLException.class,
                    () -> createCrossCustomerGrant(connection, firstCustomerId, membershipId, secondResourceId));

            assertTrue(firstResourceId > 0);
        }
    }

    private static void assertTableExists(Connection connection, String tableName) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name = ?
                """)) {
            statement.setString(1, tableName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
            }
        }
    }

    private static long createCustomer(Connection connection, String externalRef) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO trakl_customers (customer_type, status, external_ref)
                VALUES ('FLEET', 'PENDING', ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, externalRef);
            statement.executeUpdate();
            try (ResultSet resultSet = statement.getGeneratedKeys()) {
                assertTrue(resultSet.next());
                return resultSet.getLong(1);
            }
        }
    }

    private static int createDevice(Connection connection, String uniqueId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO tc_devices (name, uniqueid)
                VALUES (?, ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, uniqueId);
            statement.setString(2, uniqueId);
            statement.executeUpdate();
            try (ResultSet resultSet = statement.getGeneratedKeys()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private static long createDeviceResource(Connection connection, long customerId, int deviceId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO trakl_customer_resources (customer_id, resource_type, device_id, status)
                VALUES (?, 'DEVICE', ?, 'ACTIVE')
                """, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, customerId);
            statement.setInt(2, deviceId);
            statement.executeUpdate();
            try (ResultSet resultSet = statement.getGeneratedKeys()) {
                assertTrue(resultSet.next());
                return resultSet.getLong(1);
            }
        }
    }

    private static int createUser(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO tc_users (name, email, login)
                VALUES ('TRAKL PostgreSQL Test', 'trakl-pg-test@example.invalid', 'trakl-pg-test')
                """, Statement.RETURN_GENERATED_KEYS)) {
            statement.executeUpdate();
            try (ResultSet resultSet = statement.getGeneratedKeys()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private static long createMembership(Connection connection, long customerId, int userId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO trakl_memberships (customer_id, traccar_user_id, role, status)
                VALUES (?, ?, 'FLEET_OWNER', 'ACTIVE')
                """, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, customerId);
            statement.setInt(2, userId);
            statement.executeUpdate();
            try (ResultSet resultSet = statement.getGeneratedKeys()) {
                assertTrue(resultSet.next());
                return resultSet.getLong(1);
            }
        }
    }

    private static void createCrossCustomerGrant(
            Connection connection, long customerId, long membershipId, long resourceId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO trakl_membership_resource_grants (customer_id, membership_id, resource_id)
                VALUES (?, ?, ?)
                """)) {
            statement.setLong(1, customerId);
            statement.setLong(2, membershipId);
            statement.setLong(3, resourceId);
            statement.executeUpdate();
        }
    }
}
