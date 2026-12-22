package org.traccar.trakl.domain;

/**
 * Limits the generic tracking WebSocket to authenticated TRAKL customers.
 * Platform staff must use explicitly scoped and audited platform endpoints.
 */
public final class TraklWebSocketIdentityPolicy {

    private TraklWebSocketIdentityPolicy() {
    }

    public static boolean allowsCustomerTrackingSocket(TraklIdentityResolver.Identity identity) {
        return identity != null
                && identity.classification() == TraklIdentityResolver.Classification.CUSTOMER
                && identity.customerContext() != null
                && identity.platformStaff() == null;
    }
}
