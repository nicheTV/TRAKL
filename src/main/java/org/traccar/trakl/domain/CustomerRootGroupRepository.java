package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;
import javax.sql.DataSource;

public final class CustomerRootGroupRepository {

    @FunctionalInterface
    public interface RootGroupProvisioner {
        int ensureRootGroup(Integer registeredGroupId) throws Exception;
    }

    private final DataSource dataSource;

    @Inject
    public CustomerRootGroupRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public int ensureRootGroup(long customerId, RootGroupProvisioner provisioner) throws Exception {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Integer registeredGroupId = lockCustomer(connection, customerId);
                int groupId = provisioner.ensureRootGroup(registeredGroupId);
                if (groupId <= 0) {
                    throw new IllegalStateException("TRAKL root group ID must be positive");
                }
                registerRootGroup(connection, customerId, groupId);
                connection.commit();
                return groupId;
            } catch (Exception error) {
                connection.rollback();
                throw error;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to register TRAKL customer root group", error);
        }
    }

    private static Integer lockCustomer(Connection connection, long customerId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT traccar_root_group_id
                FROM trakl_customers
                WHERE id = ?
                FOR UPDATE
                """)) {
            statement.setLong(1, customerId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException("TRAKL customer does not exist");
                }
                int groupId = resultSet.getInt("traccar_root_group_id");
                return resultSet.wasNull() ? null : groupId;
            }
        }
    }

    private static void registerRootGroup(Connection connection, long customerId, int groupId)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                UPDATE trakl_customers
                SET traccar_root_group_id = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                  AND (traccar_root_group_id IS NULL OR traccar_root_group_id = ?)
                """)) {
            statement.setInt(1, groupId);
            statement.setLong(2, customerId);
            statement.setInt(3, groupId);
            if (statement.executeUpdate() != 1) {
                throw new SecurityException("TRAKL customer is already linked to a different root group");
            }
        }
    }
}
