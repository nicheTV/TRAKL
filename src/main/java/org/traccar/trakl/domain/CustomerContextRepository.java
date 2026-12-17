package org.traccar.trakl.domain;

import jakarta.inject.Inject;

import java.sql.SQLException;
import java.util.Optional;
import javax.sql.DataSource;
import jakarta.inject.Inject;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.Optional;

public final class CustomerContextRepository {

    private static final String FIND_ACTIVE_CONTEXT = """
            SELECT c.id AS customer_id, m.id AS membership_id,
                   m.traccar_user_id, c.customer_type, m.role
            FROM trakl_memberships m
            INNER JOIN trakl_customers c ON c.id = m.customer_id
            WHERE m.traccar_user_id = ?
              AND m.status = 'ACTIVE'
              AND c.status = 'ACTIVE'
            LIMIT 2
            """;

    private final DataSource dataSource;

    @Inject
    public CustomerContextRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Optional<TraklCustomerContext> findActiveContext(int traccarUserId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(FIND_ACTIVE_CONTEXT)) {
            statement.setInt(1, traccarUserId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }

                var context = new TraklCustomerContext(
                        resultSet.getLong("customer_id"),
                        resultSet.getLong("membership_id"),
                        resultSet.getInt("traccar_user_id"),
                        TraklCustomerType.valueOf(resultSet.getString("customer_type")),
                        TraklRole.valueOf(resultSet.getString("role")));

                if (resultSet.next()) {
                    throw new IllegalStateException(
                            "Multiple active TRAKL customer memberships for Traccar user " + traccarUserId);
                }

                return Optional.of(context);
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL customer context", error);
        }
    }
}
