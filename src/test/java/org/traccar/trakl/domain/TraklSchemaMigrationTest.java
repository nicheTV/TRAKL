package org.traccar.trakl.domain;

import liquibase.Contexts;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.resource.DirectoryResourceAccessor;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

        var resourceAccessor = new DirectoryResourceAccessor(changelogDirectory);
        Database database = DatabaseFactory.getInstance().openDatabase(
                url, username, password, "org.postgresql.Driver",
                null, null, null, resourceAccessor);
        try (Liquibase liquibase = new Liquibase("changelog-master.xml", resourceAccessor, database)) {
            liquibase.update(new Contexts());
        }

        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            assertTableExists(connection, "trakl_customers");
            assertTableExists(connection, "trakl_command_operations");
            assertTableExists(connection, "trakl_invitations");
            assertTableExists(connection, "trakl_invitation_resource_grants");
            assertTableExists(connection, "trakl_operator_tracking_grants");
            assertTableExists(connection, "trakl_platform_staff");
            assertColumnExists(connection, "trakl_platform_staff", "traccar_user_id");
            assertColumnExists(connection, "trakl_platform_staff", "staff_role");
            assertColumnExists(connection, "trakl_platform_staff", "enrollment_source");
            assertColumnExists(connection, "trakl_memberships", "operator_admin_enabled");
            assertColumnExists(connection, "trakl_memberships", "vehicle_command_enabled");
            assertColumnExists(connection, "trakl_invitations", "vehicle_command_enabled");

            long firstCustomerId = createCustomer(connection, "pg-test-customer-1");
            long secondCustomerId = createCustomer(connection, "pg-test-customer-2");
            int deviceId = createDevice(connection, "trakl-pg-test-device-1");
            long firstResourceId = createDeviceResource(connection, firstCustomerId, deviceId);

            assertThrows(SQLException.class,
                    () -> createDeviceResource(connection, secondCustomerId, deviceId));

            int userId = createUser(connection);
            long membershipId = createMembership(connection, firstCustomerId, userId);
            verifyManagerDelegationConstraint(connection, membershipId);
            long secondResourceId = createDeviceResource(connection, secondCustomerId, createDevice(
                    connection, "trakl-pg-test-device-2"));

            assertThrows(SQLException.class,
                    () -> createCrossCustomerGrant(connection, firstCustomerId, membershipId, secondResourceId));

            assertTrue(firstResourceId > 0);
            verifyConcurrentRetailDeviceLimit(connection, url, username, password);
            verifyRootGroupRegistration(connection, url, username, password);
        }
    }

    private static void verifyConcurrentRetailDeviceLimit(
            Connection connection, String url, String username, String password) throws Exception {
        long customerId = createCustomer(connection, "pg-retail-concurrency-customer");
        int rootGroupId = createGroup(connection, "pg-retail-concurrency-root");
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE trakl_customers
                SET status = 'ACTIVE', root_group_id = ?
                WHERE id = ?
                """)) {
            statement.setInt(1, rootGroupId);
            statement.setLong(2, customerId);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO trakl_entitlements (customer_id, product_code, status, starts_at, vehicle_limit)
                VALUES (?, 'RETAIL', 'ACTIVE', CURRENT_TIMESTAMP, 1)
                """)) {
            statement.setLong(1, customerId);
            statement.executeUpdate();
        }

        int firstDeviceId = createDevice(connection, "trakl-pg-retail-concurrent-device-1");
        int secondDeviceId = createDevice(connection, "trakl-pg-retail-concurrent-device-2");
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(url);
        dataSource.setUser(username);
        dataSource.setPassword(password);
        CustomerResourceAssignmentRepository repository = new CustomerResourceAssignmentRepository(dataSource);

        CountDownLatch start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> tryAssign(repository, customerId, firstDeviceId, start));
            var second = executor.submit(() -> tryAssign(repository, customerId, secondDeviceId, start));
            start.countDown();
            int successfulAssignments = (first.get(30, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(30, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, successfulAssignments);
        } finally {
            executor.shutdownNow();
        }
    }

    private static void verifyRootGroupRegistration(
            Connection connection, String url, String username, String password) throws Exception {
        long customerId = createCustomer(connection, "pg-root-group-registration-customer");
        int rootGroupId = createGroup(connection, "pg-root-group-registration-root");
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(url);
        dataSource.setUser(username);
        dataSource.setPassword(password);
        CustomerRootGroupRepository repository = new CustomerRootGroupRepository(dataSource);

        int registeredId = repository.ensureRootGroup(customerId, existingId -> {
            assertEquals(null, existingId);
            return rootGroupId;
        });
        assertEquals(rootGroupId, registeredId);

        int reusedId = repository.ensureRootGroup(customerId, existingId -> {
            assertEquals(rootGroupId, existingId);
            return rootGroupId;
        });
        assertEquals(rootGroupId, reusedId);

        int conflictingGroupId = createGroup(connection, "pg-root-group-registration-conflict");
        assertThrows(SecurityException.class,
                () -> repository.ensureRootGroup(customerId, existingId -> conflictingGroupId));

        assertThrows(SecurityException.class,
                () -> repository.ensureRootGroup(Long.MAX_VALUE, existingId -> rootGroupId));

        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT root_group_id
                FROM trakl_customers
                WHERE id = ?
                """)) {
            statement.setLong(1, customerId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertEquals(rootGroupId, resultSet.getInt("root_group_id"));
            }
        }
    }

    private static boolean tryAssign(
            CustomerResourceAssignmentRepository repository,
            long customerId,
            int deviceId,
            CountDownLatch start) throws InterruptedException {
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent assignment test did not start");
        }
        try {
            repository.assignDevice(customerId, deviceId);
            return true;
        } catch (SecurityException expected) {
            return false;
        }
    }

    private static int createGroup(Connection connection, String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO tc_groups (name)
                VALUES (?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.executeUpdate();
            try (ResultSet resultSet = statement.getGeneratedKeys()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private static void verifyManagerDelegationConstraint(Connection connection, long membershipId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT operator_admin_enabled, vehicle_command_enabled
                FROM trakl_memberships
                WHERE id = ?
                """)) {
            statement.setLong(1, membershipId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertFalse(resultSet.getBoolean("operator_admin_enabled"));
                assertFalse(resultSet.getBoolean("vehicle_command_enabled"));
            }
        }

        assertThrows(SQLException.class, () -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    UPDATE trakl_memberships
                    SET operator_admin_enabled = TRUE
                    WHERE id = ?
                    """)) {
                statement.setLong(1, membershipId);
                statement.executeUpdate();
            }
        });

        assertThrows(SQLException.class, () -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    UPDATE trakl_memberships SET vehicle_command_enabled = TRUE WHERE id = ?
                    """)) {
                statement.setLong(1, membershipId);
                statement.executeUpdate();
            }
        });

        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE trakl_memberships
                SET role = 'FLEET_MANAGER', operator_admin_enabled = TRUE
                WHERE id = ?
                """)) {
            statement.setLong(1, membershipId);
            assertEquals(1, statement.executeUpdate());
        }

        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE trakl_memberships SET vehicle_command_enabled = TRUE WHERE id = ?
                """)) {
            statement.setLong(1, membershipId);
            assertEquals(1, statement.executeUpdate());
        }

        assertThrows(SQLException.class, () -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    UPDATE trakl_memberships
                    SET role = 'FLEET_OPERATOR'
                    WHERE id = ?
                    """)) {
                statement.setLong(1, membershipId);
                statement.executeUpdate();
            }
        });
    }

    private static void assertColumnExists(Connection connection, String tableName, String columnName)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT column_name
                FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = ? AND column_name = ?
                """)) {
            statement.setString(1, tableName);
            statement.setString(2, columnName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
            }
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
