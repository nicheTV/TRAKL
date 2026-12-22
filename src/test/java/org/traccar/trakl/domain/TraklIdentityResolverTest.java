package org.traccar.trakl.domain;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TraklIdentityResolverTest {

    private JdbcDataSource dataSource;
    private TraklIdentityResolver resolver;

    @BeforeEach
    public void setUp() throws Exception {
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:traklidentity" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE trakl_customers (
                        id BIGINT PRIMARY KEY,
                        customer_type VARCHAR(16),
                        status VARCHAR(24)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_memberships (
                        id BIGINT PRIMARY KEY,
                        customer_id BIGINT,
                        traccar_user_id INT,
                        role VARCHAR(32),
                        status VARCHAR(24)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_platform_staff (
                        id BIGINT PRIMARY KEY,
                        traccar_user_id INT,
                        staff_role VARCHAR(32),
                        status VARCHAR(16),
                        revoked_at TIMESTAMP
                    )
                    """);
            statement.execute("INSERT INTO trakl_customers VALUES (1, 'FLEET', 'ACTIVE')");
            statement.execute("""
                    INSERT INTO trakl_memberships VALUES
                    (10, 1, 100, 'FLEET_OWNER', 'ACTIVE')
                    """);
            statement.execute("""
                    INSERT INTO trakl_platform_staff VALUES
                    (20, 200, 'PLATFORM_ADMIN', 'ACTIVE', NULL),
                    (21, 201, 'SUPPORT_AGENT', 'REVOKED', CURRENT_TIMESTAMP)
                    """);
        }

        resolver = new TraklIdentityResolver(new TraklIdentityRepository(dataSource));
    }

    @Test
    public void classifiesOrdinaryCustomerWithActiveMembership() throws Exception {
        var identity = resolver.resolve(100, false);

        assertEquals(TraklIdentityResolver.Classification.CUSTOMER, identity.classification());
        assertTrue(identity.hasCustomerContext());
        assertFalse(identity.hasPlatformStaff());
        assertEquals(1, identity.customerContext().customerId());
    }

    @Test
    public void adminFlagDoesNotElevateAnActiveCustomerToPlatformStaff() throws Exception {
        var identity = resolver.resolve(100, true);

        assertEquals(TraklIdentityResolver.Classification.CUSTOMER_ADMIN_FLAGGED, identity.classification());
        assertTrue(identity.hasCustomerContext());
        assertFalse(identity.hasPlatformStaff());
        assertEquals(TraklRole.FLEET_OWNER, identity.customerContext().role());
    }

    @Test
    public void explicitlyEnrolledStaffIsRecognizedIndependentlyOfAdminFlag() throws Exception {
        var identity = resolver.resolve(200, false);

        assertEquals(TraklIdentityResolver.Classification.PLATFORM_STAFF, identity.classification());
        assertFalse(identity.hasCustomerContext());
        assertTrue(identity.hasPlatformStaff());
        assertEquals(TraklPlatformStaffRole.PLATFORM_ADMIN, identity.platformStaff().role());
    }

    @Test
    public void revokedStaffDoesNotRetainPlatformAuthority() throws Exception {
        var identity = resolver.resolve(201, true);

        assertEquals(TraklIdentityResolver.Classification.UNASSIGNED_ADMIN, identity.classification());
        assertFalse(identity.hasPlatformStaff());
    }

    @Test
    public void simultaneousCustomerAndStaffIdentityFailsClosedAsConflict() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO trakl_platform_staff
                        (id, traccar_user_id, staff_role, status, revoked_at)
                    VALUES (22, 100, 'PLATFORM_ADMIN', 'ACTIVE', NULL)
                    """);
        }

        var identity = resolver.resolve(100, false);

        assertEquals(TraklIdentityResolver.Classification.IDENTITY_CONFLICT, identity.classification());
        assertTrue(identity.hasCustomerContext());
        assertTrue(identity.hasPlatformStaff());
    }

    @Test
    public void adminWithoutCustomerMembershipOrStaffEnrollmentIsNotPlatformStaff() throws Exception {
        var identity = resolver.resolve(202, true);

        assertEquals(TraklIdentityResolver.Classification.UNASSIGNED_ADMIN, identity.classification());
        assertFalse(identity.hasCustomerContext());
        assertFalse(identity.hasPlatformStaff());
    }

    @Test
    public void ordinaryUserWithoutCustomerMembershipRemainsUnassigned() throws Exception {
        var identity = resolver.resolve(203, false);

        assertEquals(TraklIdentityResolver.Classification.UNASSIGNED_USER, identity.classification());
        assertFalse(identity.hasCustomerContext());
        assertFalse(identity.hasPlatformStaff());
    }

    @Test
    public void nonPositiveUserIdIsAnonymousWithoutDatabaseLookup() throws Exception {
        var identity = resolver.resolve(0, false);

        assertEquals(TraklIdentityResolver.Classification.ANONYMOUS, identity.classification());
    }


    @Test
    public void batchRefreshReturnsOnlyUnambiguousActiveCustomerIdentities() {
        assertEquals(Set.of(100L), resolver.resolveActiveCustomerUserIds(Set.of(100L, 200L, 201L, 202L)));
    }

    @Test
    public void batchRefreshRejectsCustomerAndStaffIdentityConflict() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO trakl_platform_staff
                        (id, traccar_user_id, staff_role, status, revoked_at)
                    VALUES (22, 100, 'PLATFORM_ADMIN', 'ACTIVE', NULL)
                    """);
        }

        assertTrue(resolver.resolveActiveCustomerUserIds(Set.of(100L)).isEmpty());
    }

}
