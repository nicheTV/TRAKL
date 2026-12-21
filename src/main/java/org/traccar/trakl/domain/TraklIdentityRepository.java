package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.SQLException;
import java.util.Optional;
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

    private final DataSource dataSource;

    @Inject
    public TraklIdentityRepository(DataSource dataSource) {
        this.dataSource = dataSource;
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
