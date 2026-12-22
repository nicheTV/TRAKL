package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.sql.DataSource;

public final class TraklIdentityRepository {

    private static final String FIND_IDENTITY = """
            SELECT c.id AS customer_id, m.id AS membership_id,
                   m.traccar_user_id, c.customer_type, m.role,
                   s.id AS staff_id, s.staff_role
            FROM (SELECT CAST(? AS INTEGER) AS user_id) requested
            LEFT JOIN trakl_memberships m
                ON m.traccar_user_id = requested.user_id
               AND m.status = 'ACTIVE'
            LEFT JOIN trakl_customers c
                ON c.id = m.customer_id
               AND c.status = 'ACTIVE'
            LEFT JOIN trakl_platform_staff s
                ON s.traccar_user_id = requested.user_id
               AND s.status = 'ACTIVE'
               AND s.revoked_at IS NULL
            WHERE (m.id IS NOT NULL AND c.id IS NOT NULL)
               OR s.id IS NOT NULL
            LIMIT 2
            """;

    private static final int MAX_BATCH_SIZE = 5000;

    private final DataSource dataSource;

    @Inject
    public TraklIdentityRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Set<Long> findActiveCustomerUserIds(Collection<Long> traccarUserIds) {
        if (traccarUserIds.isEmpty()) {
            return Set.of();
        }
        if (traccarUserIds.size() > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Too many connected users for one identity refresh");
        }

        String placeholders = String.join(",", java.util.Collections.nCopies(traccarUserIds.size(), "?"));
        String sql = """
                SELECT m.traccar_user_id,
                       c.id AS customer_id,
                       s.id AS staff_id
                FROM trakl_memberships m
                LEFT JOIN trakl_customers c
                    ON c.id = m.customer_id
                   AND c.status = 'ACTIVE'
                LEFT JOIN trakl_platform_staff s
                    ON s.traccar_user_id = m.traccar_user_id
                   AND s.status = 'ACTIVE'
                   AND s.revoked_at IS NULL
                WHERE m.traccar_user_id IN (%s)
                  AND m.status = 'ACTIVE'
                UNION ALL
                SELECT s.traccar_user_id,
                       NULL AS customer_id,
                       s.id AS staff_id
                FROM trakl_platform_staff s
                WHERE s.traccar_user_id IN (%s)
                  AND s.status = 'ACTIVE'
                  AND s.revoked_at IS NULL
                  AND NOT EXISTS (
                      SELECT 1 FROM trakl_memberships m
                      WHERE m.traccar_user_id = s.traccar_user_id
                        AND m.status = 'ACTIVE'
                  )
                """.formatted(placeholders, placeholders);

        Map<Long, Integer> rowCounts = new HashMap<>();
        Map<Long, Boolean> customerRows = new HashMap<>();
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(sql)) {
            int parameter = 1;
            for (int pass = 0; pass < 2; pass++) {
                for (long userId : traccarUserIds) {
                    statement.setInt(parameter++, Math.toIntExact(userId));
                }
            }
            try (var resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    long userId = resultSet.getLong("traccar_user_id");
                    rowCounts.merge(userId, 1, Integer::sum);
                    customerRows.put(userId,
                            resultSet.getObject("customer_id") != null
                                    && resultSet.getObject("staff_id") == null);
                }
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to refresh connected TRAKL identities", error);
        }

        Set<Long> validCustomerIds = new HashSet<>();
        rowCounts.forEach((userId, count) -> {
            if (count == 1 && Boolean.TRUE.equals(customerRows.get(userId))) {
                validCustomerIds.add(userId);
            }
        });
        return Set.copyOf(validCustomerIds);
    }

    public Optional<TraklIdentitySnapshot> findIdentity(int traccarUserId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(FIND_IDENTITY)) {
            statement.setInt(1, traccarUserId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }

                TraklCustomerContext customerContext = resultSet.getObject("customer_id") == null
                        ? null : new TraklCustomerContext(
                                resultSet.getLong("customer_id"),
                                resultSet.getLong("membership_id"),
                                resultSet.getInt("traccar_user_id"),
                                TraklCustomerType.valueOf(resultSet.getString("customer_type")),
                                TraklRole.valueOf(resultSet.getString("role")));

                TraklPlatformStaff platformStaff = resultSet.getObject("staff_id") == null
                        ? null : new TraklPlatformStaff(
                                resultSet.getLong("staff_id"),
                                traccarUserId,
                                TraklPlatformStaffRole.valueOf(resultSet.getString("staff_role")));

                if (resultSet.next()) {
                    throw new IllegalStateException(
                            "Ambiguous TRAKL identity records for Traccar user " + traccarUserId);
                }

                return Optional.of(new TraklIdentitySnapshot(customerContext, platformStaff));
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL identity", error);
        }
    }
}
