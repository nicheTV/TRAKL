package org.traccar.trakl.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TraklWebSocketIdentityPolicyTest {

    private TraklIdentityResolver.Identity identity(TraklIdentityResolver.Classification classification,
            TraklCustomerContext customer, TraklPlatformStaff staff) {
        return new TraklIdentityResolver.Identity(classification, customer, staff);
    }

    @Test
    void activeCustomerCanOpenTrackingSocket() {
        var customer = new TraklCustomerContext(
                10, 20, 30, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);
        assertTrue(TraklWebSocketIdentityPolicy.allowsCustomerTrackingSocket(
                identity(TraklIdentityResolver.Classification.CUSTOMER, customer, null)));
    }

    @Test
    void platformStaffCannotUseGenericTrackingSocket() {
        var staff = new TraklPlatformStaff(1, 30, TraklPlatformStaffRole.PLATFORM_ADMIN);
        assertFalse(TraklWebSocketIdentityPolicy.allowsCustomerTrackingSocket(
                identity(TraklIdentityResolver.Classification.PLATFORM_STAFF, null, staff)));
    }

    @Test
    void administratorFlaggedCustomerAndIdentityConflictAreDenied() {
        var customer = new TraklCustomerContext(
                10, 20, 30, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);
        var staff = new TraklPlatformStaff(1, 30, TraklPlatformStaffRole.PLATFORM_ADMIN);
        assertFalse(TraklWebSocketIdentityPolicy.allowsCustomerTrackingSocket(
                identity(TraklIdentityResolver.Classification.CUSTOMER_ADMIN_FLAGGED, customer, null)));
        assertFalse(TraklWebSocketIdentityPolicy.allowsCustomerTrackingSocket(
                identity(TraklIdentityResolver.Classification.IDENTITY_CONFLICT, customer, staff)));
    }

    @Test
    void unassignedAndNullIdentitiesAreDenied() {
        assertFalse(TraklWebSocketIdentityPolicy.allowsCustomerTrackingSocket(
                identity(TraklIdentityResolver.Classification.UNASSIGNED_USER, null, null)));
        assertFalse(TraklWebSocketIdentityPolicy.allowsCustomerTrackingSocket(null));
    }
}
