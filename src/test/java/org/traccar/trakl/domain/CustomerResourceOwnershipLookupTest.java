package org.traccar.trakl.domain;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CustomerResourceOwnershipLookupTest {

    private CustomerResourceAssignmentRepository repository;

    @BeforeEach
    public void setUp() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:traklownership" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        repository = new CustomerResourceAssignmentRepository(dataSource);

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE trakl_customers (
                        id BIGINT PRIMARY KEY,
                        root_group_id INT
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_customer_resources (
                        id BIGINT PRIMARY KEY,
                        customer_id BIGINT NOT NULL,
                        device_id INT,
                        status VARCHAR(16) NOT NULL
                    )
                    """);
            statement.execute("""
                    INSERT INTO trakl_customers (id, root_group_id) VALUES
                    (1, 9001),
                    (2, NULL)
                    """);
            statement.execute("""
                    INSERT INTO trakl_customer_resources (id, customer_id, device_id, status) VALUES
                    (1, 1, 7001, 'ACTIVE'),
                    (2, 1, 7002, 'RETIRED')
                    """);
        }
    }

    @Test
    public void identifiesAssignedAndPreviouslyAssignedDevices() {
        assertTrue(repository.containsTraklOwnedResources(Set.of(7001L), Set.of()));
        assertTrue(repository.containsTraklOwnedResources(Set.of(7002L), Set.of()));
    }

    @Test
    public void identifiesRegisteredCustomerRootGroups() {
        assertTrue(repository.containsTraklOwnedResources(Set.of(), Set.of(9001L)));
    }

    @Test
    public void checksDeviceAndGroupIdsTogetherInOneLookup() {
        assertTrue(repository.containsTraklOwnedResources(Set.of(7001L, 8001L), Set.of(9001L, 9002L)));
        assertFalse(repository.containsTraklOwnedResources(Set.of(8001L), Set.of(9002L)));
    }

    @Test
    public void emptyResourceSetsDoNotQueryForOwnership() {
        assertFalse(repository.containsTraklOwnedResources(Set.of(), Set.of()));
    }
}
