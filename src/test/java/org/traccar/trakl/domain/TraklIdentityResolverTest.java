package org.traccar.trakl.domain;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TraklIdentityResolverTest {

    private TraklIdentityResolver resolver;

    @BeforeEach
    public void setUp() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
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
            statement.execute("INSERT INTO trakl_customers VALUES (1, 'FLEET', 'ACTIVE')");
            statement.execute("""
                    INSERT INTO trakl_memberships VALUES
                    (10, 1, 100, 'FLEET_OWNER', 'ACTIVE')
                    """);
        }

        resolver = new TraklIdentityResolver(new CustomerContextRepository(dataSource));
    }

    @Test
    public void classifiesOrdinaryCustomerWithActiveMembership() throws Exception {
        var identity = resolver.resolve(100, false);

        assertEquals(TraklIdentityResolver.Classification.CUSTOMER, identity.classification());
        assertTrue(identity.hasCustomerContext());
        assertEquals(1, identity.customerContext().customerId());
    }

    @Test
    public void adminFlagDoesNotElevateAnActiveCustomerToPlatformStaff() throws Exception {
        var identity = resolver.resolve(100, true);

        assertEquals(TraklIdentityResolver.Classification.CUSTOMER_ADMIN_FLAGGED, identity.classification());
        assertTrue(identity.hasCustomerContext());
        assertEquals(TraklRole.FLEET_OWNER, identity.customerContext().role());
    }

    @Test
    public void adminWithoutCustomerMembershipIsNotPlatformStaff() throws Exception {
        var identity = resolver.resolve(200, true);

        assertEquals(TraklIdentityResolver.Classification.UNASSIGNED_ADMIN, identity.classification());
        assertFalse(identity.hasCustomerContext());
    }

    @Test
    public void ordinaryUserWithoutCustomerMembershipRemainsUnassigned() throws Exception {
        var identity = resolver.resolve(201, false);

        assertEquals(TraklIdentityResolver.Classification.UNASSIGNED_USER, identity.classification());
        assertFalse(identity.hasCustomerContext());
    }

    @Test
    public void nonPositiveUserIdIsAnonymousWithoutDatabaseLookup() throws Exception {
        var identity = resolver.resolve(0, false);

        assertEquals(TraklIdentityResolver.Classification.ANONYMOUS, identity.classification());
    }

}
