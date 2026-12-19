package org.traccar.storage;

import org.traccar.model.Device;
import org.traccar.model.Permission;
import org.traccar.model.User;
import org.traccar.storage.query.Condition;

import java.util.ArrayList;
import java.util.List;

final class TraklOperatorPermissionQuery {

    private TraklOperatorPermissionQuery() {
    }

    static List<Object> additionalConditionVariables(Condition.Permission condition) {
        if (!isUserPermission(condition)) {
            return List.of();
        }
        List<Object> values = new ArrayList<>();
        values.add(condition.getOwnerId());
        if (Device.class.isAssignableFrom(condition.getPropertyClass())) {
            values.add(condition.getOwnerId());
            values.add(condition.getOwnerId());
        }
        return values;
    }

    static String apply(String legacyQuery, Condition.Permission condition) {
        if (!isUserPermission(condition)) {
            return legacyQuery;
        }

        String outputKey = Permission.getKey(condition.getPropertyClass());
        StringBuilder query = new StringBuilder();
        query.append("SELECT legacy_permissions.").append(outputKey);
        query.append(" FROM (").append(legacyQuery).append(") AS legacy_permissions");
        query.append(" WHERE NOT EXISTS (");
        query.append("SELECT 1 FROM trakl_memberships operator_membership ");
        query.append("WHERE operator_membership.traccar_user_id = ? ");
        query.append("AND operator_membership.role = 'FLEET_OPERATOR')");

        if (Device.class.isAssignableFrom(condition.getPropertyClass())) {
            query.append(" UNION ");
            query.append("SELECT DISTINCT fleet_resource.device_id ");
            query.append("FROM trakl_customer_resources fleet_resource ");
            query.append("INNER JOIN trakl_customers fleet_customer ");
            query.append("ON fleet_customer.id = fleet_resource.customer_id ");
            query.append("INNER JOIN trakl_memberships fleet_membership ");
            query.append("ON fleet_membership.customer_id = fleet_customer.id ");
            query.append("WHERE fleet_membership.traccar_user_id = ? ");
            query.append("AND fleet_membership.role = 'FLEET_OPERATOR' ");
            query.append("AND fleet_membership.status = 'ACTIVE' ");
            query.append("AND (SELECT COUNT(*) FROM trakl_memberships unique_membership ");
            query.append("WHERE unique_membership.traccar_user_id = ? ");
            query.append("AND unique_membership.status = 'ACTIVE') = 1 ");
            query.append("AND fleet_customer.customer_type = 'FLEET' ");
            query.append("AND fleet_customer.status = 'ACTIVE' ");
            query.append("AND fleet_resource.resource_type = 'DEVICE' ");
            query.append("AND fleet_resource.status = 'ACTIVE' ");
            query.append("AND fleet_resource.device_id IS NOT NULL ");
            query.append("AND (SELECT COUNT(*) FROM trakl_entitlements active_service ");
            query.append("WHERE active_service.customer_id = fleet_customer.id ");
            query.append("AND active_service.product_code = 'FLEET_OPERATOR_SERVICE' ");
            query.append("AND active_service.status = 'ACTIVE' ");
            query.append("AND active_service.starts_at <= CURRENT_TIMESTAMP ");
            query.append("AND (active_service.ends_at IS NULL ");
            query.append("OR active_service.ends_at > CURRENT_TIMESTAMP)) = 1 ");
            query.append("AND EXISTS (SELECT 1 FROM trakl_entitlements covered_service ");
            query.append("WHERE covered_service.customer_id = fleet_customer.id ");
            query.append("AND covered_service.product_code = 'FLEET_OPERATOR_SERVICE' ");
            query.append("AND covered_service.status = 'ACTIVE' ");
            query.append("AND covered_service.starts_at <= CURRENT_TIMESTAMP ");
            query.append("AND (covered_service.ends_at IS NULL ");
            query.append("OR covered_service.ends_at > CURRENT_TIMESTAMP) ");
            query.append("AND covered_service.vehicle_limit > 0 ");
            query.append("AND covered_service.vehicle_limit >= (");
            query.append("SELECT COUNT(*) FROM trakl_customer_resources covered_resource ");
            query.append("WHERE covered_resource.customer_id = fleet_customer.id ");
            query.append("AND covered_resource.resource_type = 'DEVICE' ");
            query.append("AND covered_resource.status = 'ACTIVE'))");
        }
        return query.toString();
    }

    private static boolean isUserPermission(Condition.Permission condition) {
        return condition.getOwnerClass().equals(User.class) && condition.getOwnerId() > 0;
    }

}
