package org.traccar.trakl.domain;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CustomerContextRepositoryTest {

    private CustomerContextRepository repository;

    @BeforeEach
    public void setUp() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:traklcontext" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        repository = new CustomerContextRepository(dataSource);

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
                    INSERT INTO trakl_customers VALUES
                    (1, 'FLEET', 'ACTIVE'),
                    (2, 'FAMILY', 'SUSPENDED')
                    """);
            statement.execute("""
                    INSERT INTO trakl_memberships VALUES
                    (10, 1, 100, 'FLEET_OWNER', 'ACTIVE'),
                    (11, 1, 101, 'FLEET_MANAGER', 'REVOKED'),
                    (12, 2, 102, 'FAMILY_GUARDIAN', 'ACTIVE'),
                    (13, 1, 103, 'FLEET_MANAGER', 'ACTIVE'),
                    (14, 1, 103, 'FLEET_MANAGER', 'ACTIVE')
                    """);
        }
    }

    @Test
    public void resolvesOnlyTheAuthenticatedUsersActiveMembership() {
        var context = repository.findActiveContext(100);
        assertTrue(context.isPresent());
        assertEquals(1, context.get().customerId());
        assertEquals(10, context.get().membershipId());
        assertEquals(100, context.get().traccarUserId());
        assertEquals(TraklCustomerType.FLEET, context.get().customerType());
        assertEquals(TraklRole.FLEET_OWNER, context.get().role());
    }

    @Test
    public void revokedMembershipDoesNotResolveAnActiveContext() {
        assertFalse(repository.findActiveContext(101).isPresent());
    }

    @Test
    public void suspendedCustomerDoesNotResolveAnActiveContext() {
        assertFalse(repository.findActiveContext(102).isPresent());
    }

    @Test
    public void ambiguousActiveMembershipFailsClosed() {
        assertThrows(IllegalStateException.class, () -> repository.findActiveContext(103));
    }
}
