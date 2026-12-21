package org.traccar.trakl.domain;

import jakarta.inject.Inject;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.Optional;

public final class PlatformStaffRepository {

    private static final String FIND_ACTIVE_STAFF = """
            SELECT id, traccar_user_id, staff_role
            FROM trakl_platform_staff
            WHERE traccar_user_id = ?
              AND status = 'ACTIVE'
              AND revoked_at IS NULL
            """;

    private final DataSource dataSource;

    @Inject
    public PlatformStaffRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Optional<TraklPlatformStaff> findActiveStaff(int traccarUserId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(FIND_ACTIVE_STAFF)) {
            statement.setInt(1, traccarUserId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }

                var staff = new TraklPlatformStaff(
                        resultSet.getLong("id"),
                        resultSet.getInt("traccar_user_id"),
                        TraklPlatformStaffRole.valueOf(resultSet.getString("staff_role")));

                if (resultSet.next()) {
                    throw new IllegalStateException(
                            "Multiple active TRAKL platform staff records for Traccar user " + traccarUserId);
                }

                return Optional.of(staff);
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL platform staff identity", error);
        }
    }
}
