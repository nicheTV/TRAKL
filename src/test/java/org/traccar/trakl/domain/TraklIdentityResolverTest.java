package org.traccar.trakl.domain;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.traccar.model.User;
import org.traccar.storage.Storage;
import org.traccar.storage.query.Request;

import java.sql.Connection;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class TraklIdentityResolverTest {

    private Storage storage;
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

        storage = mock(Storage.class);
        resolver = new TraklIdentityResolver(storage, new CustomerContextRepository(dataSource));
    }

    @Test
    public void classifiesOrdinaryCustomerWithActiveMembership() throws Exception {
        when(storage.getObject(eq(User.class), any(Request.class))).thenReturn(user(100, false));

        var identity = resolver.resolve(100);

        assertEquals(TraklIdentityResolver.Classification.CUSTOMER, identity.classification());
        assertTrue(identity.hasCustomerContext());
        assertEquals(1, identity.customerContext().customerId());
    }

    @Test
    public void adminFlagDoesNotElevateAnActiveCustomerToPlatformStaff() throws Exception {
        when(storage.getObject(eq(User.class), any(Request.class))).thenReturn(user(100, true));

        var identity = resolver.resolve(100);

        assertEquals(TraklIdentityResolver.Classification.CUSTOMER_ADMIN_FLAGGED, identity.classification());
        assertTrue(identity.hasCustomerContext());
        assertEquals(TraklRole.FLEET_OWNER, identity.customerContext().role());
    }

    @Test
    public void adminWithoutCustomerMembershipIsNotPlatformStaff() throws Exception {
        when(storage.getObject(eq(User.class), any(Request.class))).thenReturn(user(200, true));

        var identity = resolver.resolve(200);

        assertEquals(TraklIdentityResolver.Classification.UNASSIGNED_ADMIN, identity.classification());
        assertFalse(identity.hasCustomerContext());
    }

    @Test
    public void ordinaryUserWithoutCustomerMembershipRemainsUnassigned() throws Exception {
        when(storage.getObject(eq(User.class), any(Request.class))).thenReturn(user(201, false));

        var identity = resolver.resolve(201);

        assertEquals(TraklIdentityResolver.Classification.UNASSIGNED_USER, identity.classification());
        assertFalse(identity.hasCustomerContext());
    }

    @Test
    public void missingAuthenticatedUserRecordFailsClosedAsUnresolved() throws Exception {
        when(storage.getObject(eq(User.class), any(Request.class))).thenReturn(null);

        var identity = resolver.resolve(202);

        assertEquals(TraklIdentityResolver.Classification.UNRESOLVED_PRINCIPAL, identity.classification());
        assertNull(identity.customerContext());
    }

    @Test
    public void nonPositiveUserIdIsAnonymousWithoutDatabaseLookup() throws Exception {
        var identity = resolver.resolve(0);

        assertEquals(TraklIdentityResolver.Classification.ANONYMOUS, identity.classification());
        assertNull(identity.customerContext());
    }

    private static User user(long id, boolean administrator) {
        User user = new User();
        user.setId(id);
        user.setAdministrator(administrator);
        return user;
    }
}
