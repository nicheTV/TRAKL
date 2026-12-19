package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.SQLException;
import javax.sql.DataSource;

public final class TraklOperatorAccessGuard {

    private final DataSource dataSource;

    @Inject
    public TraklOperatorAccessGuard(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public boolean isFleetOperator(long traccarUserId) {
        if (traccarUserId <= 0) {
            return false;
        }
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement("""
                        SELECT EXISTS (
                            SELECT 1
                            FROM trakl_memberships
                            WHERE traccar_user_id = ? AND role = 'FLEET_OPERATOR'
                        )
                        """)) {
            statement.setLong(1, traccarUserId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next() && resultSet.getBoolean(1);
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL operator write restrictions", error);
        }
    }

    public void checkWriteAllowed(long traccarUserId) {
        if (isFleetOperator(traccarUserId)) {
            throw new SecurityException("Fleet operators have read-only access");
        }
    }
}
