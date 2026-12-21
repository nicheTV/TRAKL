package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

public final class PlatformTrackingRepository {

    private final DataSource dataSource;

    @Inject
    public PlatformTrackingRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<PlatformTrackingPosition> readDevicePositions(
            TraklPlatformStaff staff, long customerId, int deviceId,
            Instant from, Instant to, int limit, int offset, String reason) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                recordAccess(connection, staff, customerId, deviceId, from, to, limit, offset, reason);
                requireActiveAssignment(connection, customerId, deviceId);
                List<PlatformTrackingPosition> positions = readPositions(
                        connection, customerId, deviceId, from, to, limit, offset);
                connection.commit();
                return positions;
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to read platform tracking oversight data", error);
        }
    }

    private static void recordAccess(
            Connection connection, TraklPlatformStaff staff, long customerId, int deviceId,
            Instant from, Instant to, int limit, int offset, String reason) throws SQLException {
        try (PreparedStatement lock = connection.prepareStatement("""
                SELECT id
                FROM trakl_platform_staff
                WHERE id = ?
                  AND traccar_user_id = ?
                  AND staff_role = 'PLATFORM_ADMIN'
                  AND status = 'ACTIVE'
                  AND revoked_at IS NULL
                FOR UPDATE
                """)) {
            lock.setLong(1, staff.id());
            lock.setInt(2, staff.traccarUserId());
            try (ResultSet resultSet = lock.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException("Active platform-admin authority is required for tracking oversight");
                }
            }
        }

        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO trakl_audit_events
                    (customer_id, actor_user_id, event_type, target_type, target_id, reason, details)
                VALUES (?, ?, 'PLATFORM_CUSTOMER_TRACKING_READ', 'DEVICE', ?, ?, ?)
                """)) {
            statement.setLong(1, customerId);
            statement.setInt(2, staff.traccarUserId());
            statement.setString(3, Integer.toString(deviceId));
            statement.setString(4, reason);
            statement.setString(5, "from=" + from + ";to=" + to + ";limit=" + limit + ";offset=" + offset);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Platform tracking access audit event was not recorded");
            }
        }
    }

    private static void requireActiveAssignment(Connection connection, long customerId, int deviceId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT 1
                FROM trakl_customer_resources r
                INNER JOIN trakl_customers c ON c.id = r.customer_id
                WHERE r.customer_id = ?
                  AND r.device_id = ?
                  AND r.resource_type = 'DEVICE'
                  AND r.status = 'ACTIVE'
                  AND c.status = 'ACTIVE'
                LIMIT 1
                """)) {
            statement.setLong(1, customerId);
            statement.setInt(2, deviceId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException("Active customer device assignment was not found");
                }
            }
        }
    }

    private static List<PlatformTrackingPosition> readPositions(
            Connection connection, long customerId, int deviceId,
            Instant from, Instant to, int limit, int offset) throws SQLException {
        List<PlatformTrackingPosition> positions = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT p.id, p.fixtime, p.valid, p.latitude, p.longitude,
                       p.speed, p.course, p.accuracy
                FROM tc_positions p
                INNER JOIN trakl_customer_resources r
                    ON r.device_id = p.deviceid
                   AND r.customer_id = ?
                   AND r.resource_type = 'DEVICE'
                   AND r.status = 'ACTIVE'
                INNER JOIN trakl_customers c
                    ON c.id = r.customer_id
                   AND c.status = 'ACTIVE'
                WHERE p.deviceid = ?
                  AND p.fixtime >= ?
                  AND p.fixtime < ?
                ORDER BY p.fixtime DESC, p.id DESC
                LIMIT ? OFFSET ?
                """)) {
            statement.setLong(1, customerId);
            statement.setInt(2, deviceId);
            statement.setTimestamp(3, Timestamp.from(from));
            statement.setTimestamp(4, Timestamp.from(to));
            statement.setInt(5, limit);
            statement.setInt(6, offset);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    positions.add(new PlatformTrackingPosition(
                            resultSet.getLong("id"),
                            resultSet.getTimestamp("fixtime"),
                            resultSet.getBoolean("valid"),
                            resultSet.getDouble("latitude"),
                            resultSet.getDouble("longitude"),
                            resultSet.getDouble("speed"),
                            resultSet.getDouble("course"),
                            resultSet.getDouble("accuracy")));
                }
            }
        }
        return positions;
    }
}
