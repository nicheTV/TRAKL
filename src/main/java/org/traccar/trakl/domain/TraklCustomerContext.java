package org.traccar.trakl.domain;

public record TraklCustomerContext(
        long customerId,
        long membershipId,
        int traccarUserId,
        TraklCustomerType customerType,
        TraklRole role) {
}
