package org.traccar.trakl.domain;

public record TraklIdentitySnapshot(
        TraklCustomerContext customerContext,
        TraklPlatformStaff platformStaff) {
}
