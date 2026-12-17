package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import javax.sql.DataSource;

public final class ProvisioningStepRepository {

    private final DataSource dataSource;

    @Inject
    public ProvisioningStepRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public TraklProvisioningStep ensureStep(long operationId, String stepKey) {
        if (operationId <= 0 || stepKey == null || stepKey.isBlank() || stepKey.length() > 64) {
            throw new IllegalArgumentException("Invalid TRAKL provisioning step identity");
        }
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Optional<TraklProvisioningStep> existing = findStep(connection, operationId, stepKey);
                if (existing.isPresent()) {
                    connection.commit();
                    return existing.get();
                }
                try (var statement = connection.prepareStatement("""
                        INSERT INTO trakl_provisioning_steps (operation_id, step_key, state)
                        VALUES (?, ?, 'PENDING')
                        """, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setLong(1, operationId);
                    statement.setString(2, stepKey);
                    statement.executeUpdate();
                    try (var keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Provisioning step insert returned no generated ID");
                        }
                        long id = keys.getLong(1);
                        connection.commit();
                        return new TraklProvisioningStep(
                                id, operationId, stepKey, TraklProvisioningStepState.PENDING,
                                0, null, null, null, null);
                    }
                }
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        } catch (SQLException error) {
            if ("23505".equals(error.getSQLState())) {
                return findStep(operationId, stepKey).orElseThrow(() ->
                        new IllegalStateException("Provisioning step conflict could not be resolved", error));
            }
            throw new IllegalStateException("Failed to create TRAKL provisioning step", error);
        }
    }

    public boolean start(long stepId) {
        return update("""
                UPDATE trakl_provisioning_steps
                SET state = 'RUNNING', attempt_count = attempt_count + 1,
                    started_at = CURRENT_TIMESTAMP, completed_at = NULL,
                    error_code = NULL, error_message = NULL
                WHERE id = ? AND state = 'PENDING'
                """, stepId);
    }

    public boolean startReconciliation(long stepId) {
        return update("""
                UPDATE trakl_provisioning_steps
                SET state = 'RUNNING', attempt_count = attempt_count + 1,
                    started_at = CURRENT_TIMESTAMP, completed_at = NULL,
                    error_code = NULL, error_message = NULL
                WHERE id = ? AND state = 'RECONCILE_REQUIRED'
                """, stepId);
    }

    public boolean complete(long stepId, String targetType, String targetId) {
        if (targetType != null && targetType.length() > 32
                || targetId != null && targetId.length() > 128) {
            throw new IllegalArgumentException("Provisioning step result exceeds storage limits");
        }
        return update("""
                UPDATE trakl_provisioning_steps
                SET state = 'COMPLETED', target_type = ?, target_id = ?,
                    completed_at = CURRENT_TIMESTAMP, error_code = NULL, error_message = NULL
                WHERE id = ? AND state = 'RUNNING'
                """, statement -> {
                statement.setString(1, targetType);
                statement.setString(2, targetId);
                statement.setLong(3, stepId);
            });
    }

    public boolean fail(long stepId, String errorCode, String errorMessage) {
        validateError(errorCode, errorMessage);
        return update("""
                UPDATE trakl_provisioning_steps
                SET state = 'FAILED', error_code = ?, error_message = ?,
                    completed_at = CURRENT_TIMESTAMP
                WHERE id = ? AND state = 'RUNNING'
                """, statement -> {
                statement.setString(1, errorCode);
                statement.setString(2, errorMessage);
                statement.setLong(3, stepId);
            });
    }

    public boolean requireReconciliation(long stepId, String errorCode, String errorMessage) {
        validateError(errorCode, errorMessage);
        return update("""
                UPDATE trakl_provisioning_steps
                SET state = 'RECONCILE_REQUIRED', error_code = ?, error_message = ?,
                    completed_at = NULL
                WHERE id = ? AND state = 'RUNNING'
                """, statement -> {
                statement.setString(1, errorCode);
                statement.setString(2, errorMessage);
                statement.setLong(3, stepId);
            });
    }

    public Optional<TraklProvisioningStep> findStep(long operationId, String stepKey) {
        try (var connection = dataSource.getConnection()) {
            return findStep(connection, operationId, stepKey);
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to load TRAKL provisioning step", error);
        }
    }

    private boolean update(String sql, long stepId) {
        return update(sql, statement -> statement.setLong(1, stepId));
    }

    private boolean update(String sql, StatementBinder binder) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            return statement.executeUpdate() == 1;
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to update TRAKL provisioning step", error);
        }
    }

    private static Optional<TraklProvisioningStep> findStep(
            Connection connection, long operationId, String stepKey) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT id, operation_id, step_key, state, attempt_count,
                       target_type, target_id, error_code, error_message
                FROM trakl_provisioning_steps
                WHERE operation_id = ? AND step_key = ?
                """)) {
            statement.setLong(1, operationId);
            statement.setString(2, stepKey);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(new TraklProvisioningStep(
                        resultSet.getLong("id"),
                        resultSet.getLong("operation_id"),
                        resultSet.getString("step_key"),
                        TraklProvisioningStepState.valueOf(resultSet.getString("state")),
                        resultSet.getInt("attempt_count"),
                        resultSet.getString("target_type"),
                        resultSet.getString("target_id"),
                        resultSet.getString("error_code"),
                        resultSet.getString("error_message")));
            }
        }
    }

    private static void validateError(String errorCode, String errorMessage) {
        if (errorCode == null || errorCode.isBlank() || errorCode.length() > 64
                || errorMessage != null && errorMessage.length() > 1000) {
            throw new IllegalArgumentException("Invalid TRAKL provisioning step error");
        }
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
