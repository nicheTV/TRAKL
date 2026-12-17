package org.traccar.trakl.domain;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;
import javax.sql.DataSource;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CustomerContextRepositoryTest {

    private DataSource dataSource;
    private CustomerContextRepository repository;

    @BeforeEach
    public void setUp() throws Exception {
        JdbcDataSource h2 = new JdbcDataSource();
        h2.setURL("jdbc:h2:mem:traklcontext;DB_CLOSE_DELAY=-1");
        dataSource = h2;
        repository = new CustomerContextRepository(dataSource);

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS trakl_memberships");
            statement.execute("DROP TABLE IF EXISTS trakl_customers");
            statement.execute("""
                    CREATE TABLE trakl_customers (
                        id BIGINT PRIMARY KEY,
                        customer_type VARCHAR(16) NOT NULL,
                        status VARCHAR(24) NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_memberships (
                        id BIGINT PRIMARY KEY,
                        customer_id BIGINT NOT NULL,
                        traccar_user_id INT NOT NULL,
                        role VARCHAR(32) NOT NULL,
                        status VARCHAR(24) NOT NULL
                    )
                    """);
            statement.execute("""
                    INSERT INTO trakl_customers (id, customer_type, status)
                    VALUES (10, 'FLEET', 'ACTIVE')
                    """);
            statement.execute("""
                    INSERT INTO trakl_memberships (id, customer_id, traccar_user_id, role, status)
                    VALUES (20, 10, 7, 'FLEET_OWNER', 'ACTIVE')
                    """);
        }
    }

    @Test
    public void resolvesExactlyOneActiveCustomerContext() {
        var result = repository.findActiveContext(7);

        assertEquals(
                new TraklCustomerContext(10L, 20L, 7, TraklCustomerType.FLEET, TraklRole.FLEET_OWNER),
                result.orElseThrow());
    }

    @Test
    public void missingMembershipFailsClosed() {
        assertTrue(repository.findActiveContext(999).isEmpty());
    }

    @Test
    public void ambiguousActiveMembershipFailsClosed() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO trakl_memberships (id, customer_id, traccar_user_id, role, status)
                    VALUES (21, 10, 7, 'FLEET_OPERATOR', 'ACTIVE')
                    """);
        }

        assertThrows(IllegalStateException.class, () -> repository.findActiveContext(7));
    }

    @Test
    public void suspendedCustomerFailsClosed() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("UPDATE trakl_customers SET status = 'SUSPENDED' WHERE id = 10");
        }

        assertTrue(repository.findActiveContext(7).isEmpty());
    }
}
