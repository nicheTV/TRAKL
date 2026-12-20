package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.SQLException;
import javax.sql.DataSource;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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


    public Set<Long> getFleetOperatorUserIds(Collection<Long> traccarUserIds) {
        List<Long> userIds = traccarUserIds.stream()
                .filter(userId -> userId > 0)
                .distinct()
                .toList();
        Set<Long> operatorUserIds = new HashSet<>();
        for (int offset = 0; offset < userIds.size(); offset += 500) {
            List<Long> batch = userIds.subList(offset, Math.min(offset + 500, userIds.size()));
            String placeholders = String.join(",", Collections.nCopies(batch.size(), "?"));
            String sql = "SELECT DISTINCT traccar_user_id FROM trakl_memberships "
                    + "WHERE role = 'FLEET_OPERATOR' AND traccar_user_id IN (" + placeholders + ")";
            try (var connection = dataSource.getConnection();
                    var statement = connection.prepareStatement(sql)) {
                for (int i = 0; i < batch.size(); i++) {
                    statement.setLong(i + 1, batch.get(i));
                }
                try (var resultSet = statement.executeQuery()) {
                    while (resultSet.next()) {
                        operatorUserIds.add(resultSet.getLong(1));
                    }
                }
            } catch (SQLException error) {
                throw new IllegalStateException("Failed to resolve TRAKL operator access", error);
            }
        }
        return Set.copyOf(operatorUserIds);
    }

    public void checkWriteAllowed(long traccarUserId) {
        if (isFleetOperator(traccarUserId)) {
            throw new SecurityException("Fleet operators have read-only access");
        }
    }
}
