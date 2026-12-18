package org.traccar.trakl.domain;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class TraklCommandDispatchPolicyTest {

    private TraklCommandDispatchPolicy policy;

    @BeforeEach
    public void setUp() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:traklcommandguard" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE trakl_customer_resources (
                        id BIGINT PRIMARY KEY,
                        customer_id BIGINT NOT NULL,
                        device_id INT,
                        status VARCHAR(16) NOT NULL
                    )
                    """);
            statement.execute("""
                    INSERT INTO trakl_customer_resources (id, customer_id, device_id, status)
                    VALUES (1, 10, 101, 'ACTIVE'), (2, 10, 102, 'RETIRED')
                    """);
        }
        policy = new TraklCommandDispatchPolicy(new CustomerResourceAssignmentRepository(dataSource));
    }

    @Test
    public void ordinaryTraccarDeviceRemainsAvailableToTraccarCommandFlow() {
        assertDoesNotThrow(() -> policy.checkDispatchAllowed(999));
    }

    @Test
    public void activeTraklDeviceCannotUseStandardCommandDispatch() {
        assertThrows(SecurityException.class, () -> policy.checkDispatchAllowed(101));
    }

    @Test
    public void retiredTraklDeviceCannotFallBackToUnrestrictedTraccarCommands() {
        assertThrows(SecurityException.class, () -> policy.checkDispatchAllowed(102));
    }

    @Test
    public void invalidDeviceIdentifierFailsClosed() {
        assertThrows(SecurityException.class, () -> policy.checkDispatchAllowed(0));
    }
}
