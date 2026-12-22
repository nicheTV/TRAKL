package org.traccar.trakl.domain;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class TraklReportDeviceAuthorizationRepositoryTest {

    private JdbcDataSource dataSource;
    private TraklReportDeviceAuthorizationRepository repository;

    @BeforeEach
    public void setUp() throws Exception {
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:traklreport" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        repository = new TraklReportDeviceAuthorizationRepository(dataSource);
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE trakl_customers (
                        id BIGINT PRIMARY KEY, customer_type VARCHAR(16), status VARCHAR(16)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_memberships (
                        id BIGINT PRIMARY KEY, customer_id BIGINT, traccar_user_id INT,
                        role VARCHAR(32), status VARCHAR(16)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_customer_resources (
                        id BIGINT PRIMARY KEY, customer_id BIGINT, resource_type VARCHAR(16),
                        device_id BIGINT, status VARCHAR(16)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_entitlements (
                        customer_id BIGINT, product_code VARCHAR(64), status VARCHAR(16),
                        starts_at TIMESTAMP, ends_at TIMESTAMP, vehicle_limit INT
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_membership_resource_grants (
                        membership_id BIGINT, customer_id BIGINT, resource_id BIGINT,
                        granted_at TIMESTAMP, revoked_at TIMESTAMP
                    )
                    """);
            statement.execute("""
                    INSERT INTO trakl_customers VALUES
                        (1, 'RETAIL', 'ACTIVE'), (2, 'FLEET', 'ACTIVE'), (3, 'FAMILY', 'ACTIVE')
                    """);
            statement.execute("""
                    INSERT INTO trakl_memberships VALUES
                        (11, 1, 101, 'RETAIL_OWNER', 'ACTIVE'),
                        (21, 2, 201, 'FLEET_OWNER', 'ACTIVE'),
                        (22, 2, 202, 'FLEET_OPERATOR', 'ACTIVE'),
                        (31, 3, 301, 'FAMILY_GUARDIAN', 'ACTIVE'),
                        (32, 3, 302, 'FAMILY_GUARDIAN', 'ACTIVE')
                    """);
            statement.execute("""
                    INSERT INTO trakl_customer_resources VALUES
                        (1001, 1, 'DEVICE', 501, 'ACTIVE'),
                        (2001, 2, 'DEVICE', 601, 'ACTIVE'),
                        (2002, 2, 'DEVICE', 602, 'ACTIVE'),
                        (3001, 3, 'DEVICE', 701, 'ACTIVE'),
                        (3002, 3, 'DEVICE', 702, 'ACTIVE'),
                        (3003, 3, 'GROUP', NULL, 'ACTIVE')
                    """);
            statement.execute("""
                    INSERT INTO trakl_entitlements VALUES
                        (1, 'RETAIL_SERVICE', 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00', NULL, NULL),
                        (2, 'FLEET_SERVICE', 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00', NULL, NULL),
                        (3, 'FAMILY_SERVICE', 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00', NULL, NULL)
                    """);
            statement.execute("""
                    INSERT INTO trakl_membership_resource_grants VALUES
                        (31, 3, 3001, CURRENT_TIMESTAMP, NULL),
                        (32, 3, 3002, CURRENT_TIMESTAMP, NULL)
                    """);
        }
    }

    @Test
    public void retailOwnerReceivesOnlyActiveAssignedDeviceIds() {
        assertEquals(Set.of(501L), repository.findAuthorizedDeviceIds(
                new TraklCustomerContext(1, 11, 101, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER)));
    }

    @Test
    public void fleetOwnerReceivesFleetDevicesButOperatorRequiresCoveredService() throws Exception {
        var owner = new TraklCustomerContext(2, 21, 201, TraklCustomerType.FLEET, TraklRole.FLEET_OWNER);
        var operator = new TraklCustomerContext(2, 22, 202, TraklCustomerType.FLEET, TraklRole.FLEET_OPERATOR);
        assertEquals(Set.of(601L, 602L), repository.findAuthorizedDeviceIds(owner));
        assertEquals(Set.of(), repository.findAuthorizedDeviceIds(operator));

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO trakl_entitlements VALUES
                    (2, 'FLEET_OPERATOR_SERVICE', 'ACTIVE', CURRENT_TIMESTAMP, NULL, 2)
                    """);
        }
        assertEquals(Set.of(601L, 602L), repository.findAuthorizedDeviceIds(operator));
    }

    @Test
    public void operatorServiceMustCoverEveryActiveFleetDevice() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO trakl_entitlements VALUES
                    (2, 'FLEET_OPERATOR_SERVICE', 'ACTIVE', CURRENT_TIMESTAMP, NULL, 1)
                    """);
        }
        var operator = new TraklCustomerContext(2, 22, 202, TraklCustomerType.FLEET, TraklRole.FLEET_OPERATOR);
        assertEquals(Set.of(), repository.findAuthorizedDeviceIds(operator));
    }

    @Test
    public void familyGuardianReceivesOnlyExplicitlyGrantedDevices() throws Exception {
        var firstGuardian = new TraklCustomerContext(
                3, 31, 301, TraklCustomerType.FAMILY, TraklRole.FAMILY_GUARDIAN);
        var secondGuardian = new TraklCustomerContext(
                3, 32, 302, TraklCustomerType.FAMILY, TraklRole.FAMILY_GUARDIAN);
        assertEquals(Set.of(701L), repository.findAuthorizedDeviceIds(firstGuardian));
        assertEquals(Set.of(702L), repository.findAuthorizedDeviceIds(secondGuardian));

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE trakl_memberships SET status = 'REVOKED' WHERE id = 31
                    """);
        }
        assertEquals(Set.of(), repository.findAuthorizedDeviceIds(firstGuardian));
    }

    @Test
    public void inactiveCustomerOrExpiredEntitlementReturnsNoDevices() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("UPDATE trakl_customers SET status = 'SUSPENDED' WHERE id = 1");
        }
        var owner = new TraklCustomerContext(1, 11, 101, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);
        assertEquals(Set.of(), repository.findAuthorizedDeviceIds(owner));
    }

    @Test
    public void membershipAndCustomerTypeMustMatchContext() {
        var wrongUser = new TraklCustomerContext(
                1, 11, 999, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);
        var wrongType = new TraklCustomerContext(
                1, 11, 101, TraklCustomerType.FAMILY, TraklRole.RETAIL_OWNER);
        assertEquals(Set.of(), repository.findAuthorizedDeviceIds(wrongUser));
        assertEquals(Set.of(), repository.findAuthorizedDeviceIds(wrongType));
    }
}
