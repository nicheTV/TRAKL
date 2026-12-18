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
        h2.setURL("jdbc:h2:mem:traklauthorization;DB_CLOSE_DELAY=-1");
        dataSource = h2;
        authorizationService = new CustomerAuthorizationService(new CustomerAuthorizationRepository(dataSource));

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS trakl_membership_resource_grants");
            statement.execute("DROP TABLE IF EXISTS trakl_customer_resources");
            statement.execute("DROP TABLE IF EXISTS trakl_operator_tracking_grants");
            statement.execute("DROP TABLE IF EXISTS trakl_entitlements");
            statement.execute("""
                    CREATE TABLE trakl_operator_tracking_grants (
                        membership_id BIGINT NOT NULL, customer_id BIGINT NOT NULL,
                        resource_id BIGINT NOT NULL, status VARCHAR(16) NOT NULL,
                        granted_at TIMESTAMP NOT NULL, revoked_at TIMESTAMP
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_customer_resources (
                        id BIGINT PRIMARY KEY,
                        customer_id BIGINT NOT NULL,
                        resource_type VARCHAR(16) NOT NULL,
                        status VARCHAR(16) NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_membership_resource_grants (
                        membership_id BIGINT NOT NULL,
                        customer_id BIGINT NOT NULL,
                        resource_id BIGINT NOT NULL,
                        granted_at TIMESTAMP NOT NULL,
                        revoked_at TIMESTAMP
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_entitlements (
                        customer_id BIGINT NOT NULL,
                        product_code VARCHAR(64) NOT NULL,
                        status VARCHAR(24) NOT NULL,
                        starts_at TIMESTAMP NOT NULL,
                        ends_at TIMESTAMP,
                        vehicle_limit INT
                    )
                    """);
            statement.execute("""
                    INSERT INTO trakl_customer_resources (id, customer_id, resource_type, status) VALUES
                    (1001, 1, 'DEVICE', 'ACTIVE'),
                    (2001, 2, 'DEVICE', 'ACTIVE'),
                    (2003, 2, 'DEVICE', 'ACTIVE'),
                    (2002, 2, 'GROUP', 'ACTIVE'),
                    (3001, 3, 'DEVICE', 'ACTIVE')
                    """);
            statement.execute("""
                    INSERT INTO trakl_entitlements (customer_id, product_code, status, starts_at)
                    VALUES
                    (1, 'RETAIL_SERVICE', 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00'),
                    (2, 'FLEET_SERVICE', 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00'),
                    (3, 'FAMILY_SERVICE', 'ACTIVE', TIMESTAMP '2020-01-01 00:00:00')
                    """);
            statement.execute("""
                    INSERT INTO trakl_membership_resource_grants
                        (membership_id, customer_id, resource_id, granted_at)
                    VALUES
                    (301, 3, 3001, CURRENT_TIMESTAMP)
                    """);
        }
    }

    @Test
    public void retailOwnerCanViewAndUseAllowlistedCommandsOnOwnDevice() {
        var context = new TraklCustomerContext(
                1, 101, 11, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);

        assertDoesNotThrow(() -> authorizationService.authorize(context, 1001, TraklAction.VIEW_TRACKING));
        assertDoesNotThrow(() -> authorizationService.authorize(context, 1001, TraklAction.ENGINE_STOP));
        assertDoesNotThrow(() -> authorizationService.authorize(context, 1001, TraklAction.ENGINE_RESUME));
    }

    @Test
    public void fleetOwnerCanCommandOwnFleetDevice() {
        var context = new TraklCustomerContext(
                2, 201, 21, TraklCustomerType.FLEET, TraklRole.FLEET_OWNER);

        assertDoesNotThrow(() -> authorizationService.authorize(context, 2001, TraklAction.ENGINE_RESUME));
    }

    @Test
    public void fleetManagerCanViewFleetButCannotCommand() {
        var context = new TraklCustomerContext(
                2, 205, 25, TraklCustomerType.FLEET, TraklRole.FLEET_MANAGER);

        assertDoesNotThrow(() -> authorizationService.authorize(context, 2001, TraklAction.VIEW_TRACKING));
        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 2001, TraklAction.ENGINE_STOP));
    }

    @Test
    public void fleetManagerCannotViewAnotherCustomersDevice() {
        var context = new TraklCustomerContext(
                2, 205, 25, TraklCustomerType.FLEET, TraklRole.FLEET_MANAGER);

        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 1001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void fleetOperatorCannotViewWithoutOperatorServiceEntitlement() {
        var context = new TraklCustomerContext(
                2, 202, 22, TraklCustomerType.FLEET, TraklRole.FLEET_OPERATOR);

        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 2001, TraklAction.VIEW_TRACKING));
        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 2001, TraklAction.ENGINE_STOP));
    }

    @Test
    public void fleetOperatorCanViewFleetWideWhenCoveredByOperatorService() throws Exception {
        try (Connection connection = dataSource.getConnection();
                var statement = connection.prepareStatement("""
                        INSERT INTO trakl_entitlements
                            (customer_id, product_code, status, starts_at, vehicle_limit)
                        VALUES (2, 'FLEET_OPERATOR_SERVICE', 'ACTIVE', CURRENT_TIMESTAMP, 2)
                        """)) {
            statement.executeUpdate();
        }

        var context = new TraklCustomerContext(
                2, 202, 22, TraklCustomerType.FLEET, TraklRole.FLEET_OPERATOR);
        assertDoesNotThrow(() -> authorizationService.authorize(context, 2001, TraklAction.VIEW_TRACKING));
        assertDoesNotThrow(() -> authorizationService.authorize(context, 2003, TraklAction.VIEW_TRACKING));
        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 2001, TraklAction.ENGINE_STOP));
    }

    @Test
    public void operatorServiceAllowanceMustCoverAllActiveFleetDevices() throws Exception {
        try (Connection connection = dataSource.getConnection();
                var statement = connection.prepareStatement("""
                        INSERT INTO trakl_entitlements
                            (customer_id, product_code, status, starts_at, vehicle_limit)
                        VALUES (2, 'FLEET_OPERATOR_SERVICE', 'ACTIVE', CURRENT_TIMESTAMP, 1)
                        """)) {
            statement.executeUpdate();
        }

        var context = new TraklCustomerContext(
                2, 202, 22, TraklCustomerType.FLEET, TraklRole.FLEET_OPERATOR);
        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 2001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void familyGuardianCanViewGrantedDeviceButCannotCommand() {
        var context = new TraklCustomerContext(
                3, 301, 31, TraklCustomerType.FAMILY, TraklRole.FAMILY_GUARDIAN);

        assertDoesNotThrow(() -> authorizationService.authorize(context, 3001, TraklAction.VIEW_TRACKING));
        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 3001, TraklAction.ENGINE_RESUME));
    }

    @Test
    public void guardianCannotViewUnassignedFamilyResource() {
        var context = new TraklCustomerContext(
                3, 302, 32, TraklCustomerType.FAMILY, TraklRole.FAMILY_GUARDIAN);

        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 3001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void customerCannotAccessAnotherCustomersResource() {
        var context = new TraklCustomerContext(
                1, 101, 11, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);

        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 2001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void fleetOwnerCannotSendVehicleCommandToGroupResource() {
        var context = new TraklCustomerContext(
                2, 201, 21, TraklCustomerType.FLEET, TraklRole.FLEET_OWNER);

        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 2002, TraklAction.ENGINE_STOP));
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
        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 1001, TraklAction.VIEW_TRACKING));
    }

    @Test
    public void mismatchedOwnerRoleAndCustomerTypeFailsClosed() {
        var context = new TraklCustomerContext(
                3, 301, 31, TraklCustomerType.FAMILY, TraklRole.FLEET_OWNER);

        assertThrows(SecurityException.class,
                () -> authorizationService.authorize(context, 3001, TraklAction.VIEW_TRACKING));
    }
}
