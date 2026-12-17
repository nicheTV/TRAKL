package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Optional;
import javax.sql.DataSource;

public final class ProvisioningOperationRepository {

    private static final String FIND_BY_KEY = """
            SELECT id, idempotency_key, request_hash, state
            FROM trakl_provisioning_operations
            WHERE idempotency_key = ?
            """;

    private final DataSource dataSource;

    @Inject
    public ProvisioningOperationRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public TraklProvisioningOperation begin(
            Long customerId,
            Integer actorUserId,
            String operationType,
            String idempotencyKey,
            String requestHash,
            String requestPayload) {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                var existing = findByKey(connection, idempotencyKey);
                if (existing.isPresent()) {
                    verifySameRequest(existing.get(), requestHash);
                    connection.commit();
                    return existing.get();
                }

                try (var statement = connection.prepareStatement("""
                        INSERT INTO trakl_provisioning_operations (
                            customer_id, initiated_by_user_id, operation_type,
                            idempotency_key, request_hash, state, request_payload
                        ) VALUES (?, ?, ?, ?, ?, 'PENDING', ?)
                        """, java.sql.Statement.RETURN_GENERATED_KEYS)) {
                    if (customerId == null) {
                        statement.setNull(1, Types.BIGINT);
                    } else {
                        statement.setLong(1, customerId);
                    }
                    if (actorUserId == null) {
                        statement.setNull(2, Types.INTEGER);
                    } else {
                        statement.setInt(2, actorUserId);
                    }
                    statement.setString(3, operationType);
                    statement.setString(4, idempotencyKey);
                    statement.setString(5, requestHash);
                    statement.setString(6, requestPayload);
                    statement.executeUpdate();
                    try (var keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Provisioning operation insert returned no generated ID");
                        }
                        var operation = new TraklProvisioningOperation(
                                keys.getLong(1), idempotencyKey, requestHash, TraklProvisioningState.PENDING);
                        connection.commit();
                        return operation;
                    }
                }
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        } catch (SQLException error) {
            if ("23505".equals(error.getSQLState())) {
                return findByIdempotencyKey(idempotencyKey)
                        .map(operation -> {
                            verifySameRequest(operation, requestHash);
                            return operation;
                        })
                        .orElseThrow(() -> new IllegalStateException(
                                "Idempotency conflict occurred but the original operation was not found", error));
            }
            throw new IllegalStateException("Failed to begin TRAKL provisioning operation", error);
        }
    }

    public boolean transition(
            long operationId,
            TraklProvisioningState expected,
            TraklProvisioningState target,
            String resultPayload) {
        String sql = """
                UPDATE trakl_provisioning_operations
                SET state = ?, result_payload = ?, updated_at = CURRENT_TIMESTAMP,
                    completed_at = CASE
                        WHEN ? IN ('COMPLETED', 'FAILED', 'CANCELLED') THEN CURRENT_TIMESTAMP
                        ELSE NULL
                    END
                WHERE id = ? AND state = ?
                """;
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(sql)) {
            statement.setString(1, target.name());
            statement.setString(2, resultPayload);
            statement.setString(3, target.name());
            statement.setLong(4, operationId);
            statement.setString(5, expected.name());
            return statement.executeUpdate() == 1;
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to transition TRAKL provisioning operation", error);
        }
    }

    private Optional<TraklProvisioningOperation> findByIdempotencyKey(String idempotencyKey) {
        try (var connection = dataSource.getConnection()) {
            return findByKey(connection, idempotencyKey);
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to reload TRAKL provisioning operation", error);
        }
    }

    private static Optional<TraklProvisioningOperation> findByKey(
            Connection connection, String idempotencyKey) throws SQLException {
        try (var statement = connection.prepareStatement(FIND_BY_KEY)) {
            statement.setString(1, idempotencyKey);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(new TraklProvisioningOperation(
                        resultSet.getLong("id"),
                        resultSet.getString("idempotency_key"),
                        resultSet.getString("request_hash"),
                        TraklProvisioningState.valueOf(resultSet.getString("state"))));
            }
        }
    }

    private static void verifySameRequest(TraklProvisioningOperation operation, String requestHash) {
        if (!operation.requestHash().equals(requestHash)) {
            throw new SecurityException("Idempotency key was already used for a different request");
        }
    }
}
