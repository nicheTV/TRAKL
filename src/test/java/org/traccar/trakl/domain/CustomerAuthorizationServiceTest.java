package org.traccar.trakl.domain;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;
import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class CustomerAuthorizationServiceTest {

    private DataSource dataSource;
    private CustomerAuthorizationService authorizationService;

    @BeforeEach
    public void setUp() throws Exception {
        JdbcDataSource h2 = new JdbcDataSource();
        h2.setURL("jdbc:h2:mem:traklauthorization" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        dataSource = h2;
        authorizationService = new CustomerAuthorizationService(
                new CustomerAuthorizationRepository(dataSource));

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE trakl_memberships (
                        id BIGINT PRIMARY KEY,
                        customer_id BIGINT NOT NULL,
                        traccar_user_id INT,
                        role VARCHAR(32),
                        status VARCHAR(24),
                        vehicle_command_enabled BOOLEAN DEFAULT FALSE
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_customer_resources (
                        id BIGINT PRIMARY KEY,
                        customer_id BIGINT NOT NULL,
                        resource_type VARCHAR(16),
                        status VARCHAR(16)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_membership_resource_grants (
                        membership_id BIGINT,
                        customer_id BIGINT,
                        resource_id BIGINT,
                        granted_at TIMESTAMP,
                        revoked_at TIMESTAMP
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_entitlements (
                        customer_id BIGINT,
                        product_code VARCHAR(64),
                        status VARCHAR(24),
                        starts_at TIMESTAMP,
                        ends_at TIMESTAMP,
                        vehicle_limit INT
                    )
                    """);
            statement.execute("""
                    INSERT INTO trakl_memberships
                        (id, customer_id, traccar_user_id, role, status, vehicle_command_enabled)
                    VALUES (101, 1, 11, 'RETAIL_OWNER', 'ACTIVE', FALSE),
                           (201, 2, 21, 'FLEET_OWNER', 'ACTIVE', FALSE),
                           (205, 2, 25, 'FLEET_MANAGER', 'ACTIVE', FALSE),
                           (202, 2, 22, 'FLEET_OPERATOR', 'ACTIVE', FALSE),
                           (301, 3, 31, 'FAMILY_GUARDIAN', 'ACTIVE', FALSE),
                           (302, 3, 32, 'FAMILY_GUARDIAN', 'ACTIVE', FALSE)
                    """);
            statement.execute("""
                    INSERT INTO trakl_customer_resources
                    VALUES (1001, 1, 'DEVICE', 'ACTIVE'),
                           (2001, 2, 'DEVICE', 'ACTIVE'),
                           (2003, 2, 'DEVICE', 'ACTIVE'),
                           (2002, 2, 'GROUP', 'ACTIVE'),
                           (3001, 3, 'DEVICE', 'ACTIVE')
                    """);
            statement.execute("""
                    INSERT INTO trakl_entitlements (customer_id, product_code, status, starts_at)
                    VALUES (1, 'RETAIL_SERVICE', 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00'),
                           (2, 'FLEET_SERVICE', 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00'),
                           (3, 'FAMILY_SERVICE', 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00')
                    """);
            statement.execute("""
                    INSERT INTO trakl_membership_resource_grants
                    VALUES (301, 3, 3001, CURRENT_TIMESTAMP, NULL)
                    """);
        }
    }

    @Test
    public void retailOwnerCanViewAndUseAllowlistedCommandsOnOwnDevice() {
        var context = new TraklCustomerContext(
                1, 101, 11, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);
        assertDoesNotThrow(() -> authorizationService.authorize(
                context, 1001, TraklAction.VIEW_TRACKING));
        assertDoesNotThrow(() -> authorizationService.authorize(
                context, 1001, TraklAction.ENGINE_STOP));
        assertDoesNotThrow(() -> authorizationService.authorize(
                context, 1001, TraklAction.ENGINE_RESUME));
    }

    @Test
    public void fleetOwnerCanCommandOwnFleetDevice() {
        var context = new TraklCustomerContext(
                2, 201, 21, TraklCustomerType.FLEET, TraklRole.FLEET_OWNER);
        assertDoesNotThrow(() -> authorizationService.authorize(
                context, 2001, TraklAction.ENGINE_RESUME));
    }

    @Test
    public void fleetManagerCanCommandOnlyWhenOwnerDelegatesAndRevocationIsImmediate() throws Exception {
        var context = new TraklCustomerContext(
                2, 205, 25, TraklCustomerType.FLEET, TraklRole.FLEET_MANAGER);
        assertDoesNotThrow(() -> authorizationService.authorize(
                context, 2001, TraklAction.VIEW_TRACKING));
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 2001, TraklAction.ENGINE_STOP));

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE trakl_memberships
                    SET vehicle_command_enabled = TRUE
                    WHERE id = 205
                    """);
        }
        assertDoesNotThrow(() -> authorizationService.authorize(
                context, 2001, TraklAction.ENGINE_STOP));
        assertDoesNotThrow(() -> authorizationService.authorize(
                context, 2001, TraklAction.ENGINE_RESUME));

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE trakl_memberships
                    SET vehicle_command_enabled = FALSE
                    WHERE id = 205
                    """);
        }
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 2001, TraklAction.ENGINE_RESUME));
    }

    @Test
    public void revokedMembershipCannotUsePreviouslyResolvedContext() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE trakl_memberships SET status = 'REVOKED'
                    WHERE id = 205
                    """);
        }
        var context = new TraklCustomerContext(
                2, 205, 25, TraklCustomerType.FLEET, TraklRole.FLEET_MANAGER);
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 2001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void fleetManagerCannotViewAnotherCustomersDevice() {
        var context = new TraklCustomerContext(
                2, 205, 25, TraklCustomerType.FLEET, TraklRole.FLEET_MANAGER);
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 1001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void fleetOperatorCannotViewWithoutOperatorServiceEntitlement() {
        var context = new TraklCustomerContext(
                2, 202, 22, TraklCustomerType.FLEET, TraklRole.FLEET_OPERATOR);
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 2001, TraklAction.VIEW_TRACKING));
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 2001, TraklAction.ENGINE_STOP));
    }

    @Test
    public void fleetOperatorCanViewFleetWideWhenCoveredByOperatorService() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO trakl_entitlements
                    VALUES (2, 'FLEET_OPERATOR_SERVICE', 'ACTIVE', CURRENT_TIMESTAMP, NULL, 2)
                    """);
        }
        var context = new TraklCustomerContext(
                2, 202, 22, TraklCustomerType.FLEET, TraklRole.FLEET_OPERATOR);
        assertDoesNotThrow(() -> authorizationService.authorize(
                context, 2001, TraklAction.VIEW_TRACKING));
        assertDoesNotThrow(() -> authorizationService.authorize(
                context, 2003, TraklAction.VIEW_TRACKING));
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 2001, TraklAction.ENGINE_STOP));
    }

    @Test
    public void operatorServiceAllowanceMustCoverAllActiveFleetDevices() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO trakl_entitlements
                    VALUES (2, 'FLEET_OPERATOR_SERVICE', 'ACTIVE', CURRENT_TIMESTAMP, NULL, 1)
                    """);
        }
        var context = new TraklCustomerContext(
                2, 202, 22, TraklCustomerType.FLEET, TraklRole.FLEET_OPERATOR);
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 2001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void fleetOperatorCannotViewFleetGroupResource() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO trakl_entitlements
                    VALUES (2, 'FLEET_OPERATOR_SERVICE', 'ACTIVE', CURRENT_TIMESTAMP, NULL, 2)
                    """);
        }
        var context = new TraklCustomerContext(
                2, 202, 22, TraklCustomerType.FLEET, TraklRole.FLEET_OPERATOR);
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 2002, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void familyGuardianCanViewGrantedDeviceButCannotCommand() {
        var context = new TraklCustomerContext(
                3, 301, 31, TraklCustomerType.FAMILY, TraklRole.FAMILY_GUARDIAN);
        assertDoesNotThrow(() -> authorizationService.authorize(
                context, 3001, TraklAction.VIEW_TRACKING));
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 3001, TraklAction.ENGINE_RESUME));
    }

    @Test
    public void guardianCannotViewUnassignedFamilyResource() {
        var context = new TraklCustomerContext(
                3, 302, 32, TraklCustomerType.FAMILY, TraklRole.FAMILY_GUARDIAN);
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 3001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void customerCannotAccessAnotherCustomersResource() {
        var context = new TraklCustomerContext(
                1, 101, 11, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 2001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void fleetOwnerCannotSendVehicleCommandToGroupResource() {
        var context = new TraklCustomerContext(
                2, 201, 21, TraklCustomerType.FLEET, TraklRole.FLEET_OWNER);
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 2002, TraklAction.ENGINE_STOP));
    }

    @Test
    public void expiredEntitlementBlocksAccess() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE trakl_entitlements
                    SET ends_at = TIMESTAMP '2020-01-02 00:00:00'
                    WHERE customer_id = 1
                    """);
        }
        var context = new TraklCustomerContext(
                1, 101, 11, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 1001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void mismatchedOwnerRoleAndCustomerTypeFailsClosed() {
        var context = new TraklCustomerContext(
                3, 301, 31, TraklCustomerType.FAMILY, TraklRole.FLEET_OWNER);
        assertThrows(SecurityException.class, () -> authorizationService.authorize(
                context, 3001, TraklAction.VIEW_TRACKING));
    }
}
