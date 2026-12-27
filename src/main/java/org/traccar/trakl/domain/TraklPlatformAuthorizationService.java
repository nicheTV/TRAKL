package org.traccar.trakl.domain;

import jakarta.inject.Inject;

public final class TraklPlatformAuthorizationService {

    @Inject
    public TraklPlatformAuthorizationService() {
    }

    public boolean hasCapability(TraklPlatformStaff staff, TraklPlatformCapability capability) {
        if (staff == null || capability == null) {
            return false;
        }

        return switch (staff.role()) {
            case PLATFORM_ADMIN -> switch (capability) {
                case PLATFORM_CONFIGURATION_READ, PLATFORM_CONFIGURATION_WRITE,
                        STAFF_IDENTITY_MANAGE, CUSTOMER_ACCOUNT_MANAGE, CUSTOMER_OVERVIEW_READ,
                        CUSTOMER_TRACKING_READ,
                        INFRASTRUCTURE_DIAGNOSTICS_READ, PLATFORM_INFRASTRUCTURE_CONTROL,
                        DEVICE_TECHNICAL_METADATA_READ,
                        AUDIT_SECURITY_READ, AUDIT_OPERATIONAL_READ, SUPPORT_ACCESS_APPROVE -> true;
                case SUPPORT_SCOPED_READ -> false;
            };
            case PLATFORM_OPERATIONS -> switch (capability) {
                case INFRASTRUCTURE_DIAGNOSTICS_READ, DEVICE_TECHNICAL_METADATA_READ,
                        AUDIT_OPERATIONAL_READ -> true;
                default -> false;
            };
            case SUPPORT_AGENT -> capability == TraklPlatformCapability.SUPPORT_SCOPED_READ;
        };
    }

    public void authorize(TraklPlatformStaff staff, TraklPlatformCapability capability) {
        if (!hasCapability(staff, capability)) {
            throw new SecurityException("Platform staff identity is not authorized for this capability");
        }
    }
}
