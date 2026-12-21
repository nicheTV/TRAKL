package org.traccar.trakl.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TraklPlatformAuthorizationServiceTest {

    private final TraklPlatformAuthorizationService service = new TraklPlatformAuthorizationService();

    @Test
    public void platformAdminHasAdministrativeCapabilitiesButNotDirectTrackingOrCommands() {
        var staff = staff(TraklPlatformStaffRole.PLATFORM_ADMIN);

        assertTrue(service.hasCapability(staff, TraklPlatformCapability.CUSTOMER_ACCOUNT_MANAGE));
        assertTrue(service.hasCapability(staff, TraklPlatformCapability.STAFF_IDENTITY_MANAGE));
        assertTrue(service.hasCapability(staff, TraklPlatformCapability.AUDIT_SECURITY_READ));
        assertTrue(service.hasCapability(staff, TraklPlatformCapability.CUSTOMER_TRACKING_READ));
        assertFalse(service.hasCapability(staff, TraklPlatformCapability.SUPPORT_SCOPED_READ));
    }

    @Test
    public void platformOperationsIsLimitedToOperationalDiagnostics() {
        var staff = staff(TraklPlatformStaffRole.PLATFORM_OPERATIONS);

        assertTrue(service.hasCapability(staff, TraklPlatformCapability.INFRASTRUCTURE_DIAGNOSTICS_READ));
        assertTrue(service.hasCapability(staff, TraklPlatformCapability.DEVICE_TECHNICAL_METADATA_READ));
        assertTrue(service.hasCapability(staff, TraklPlatformCapability.AUDIT_OPERATIONAL_READ));
        assertFalse(service.hasCapability(staff, TraklPlatformCapability.CUSTOMER_OVERVIEW_READ));
        assertFalse(service.hasCapability(staff, TraklPlatformCapability.CUSTOMER_TRACKING_READ));
        assertFalse(service.hasCapability(staff, TraklPlatformCapability.CUSTOMER_ACCOUNT_MANAGE));
        assertFalse(service.hasCapability(staff, TraklPlatformCapability.AUDIT_SECURITY_READ));
    }

    @Test
    public void supportAgentIsEligibleOnlyForSeparatelyScopedReadAccess() {
        var staff = staff(TraklPlatformStaffRole.SUPPORT_AGENT);

        assertTrue(service.hasCapability(staff, TraklPlatformCapability.SUPPORT_SCOPED_READ));
        assertFalse(service.hasCapability(staff, TraklPlatformCapability.CUSTOMER_OVERVIEW_READ));
        assertFalse(service.hasCapability(staff, TraklPlatformCapability.DEVICE_TECHNICAL_METADATA_READ));
        assertFalse(service.hasCapability(staff, TraklPlatformCapability.SUPPORT_ACCESS_APPROVE));
    }

    @Test
    public void nullIdentityAndCapabilityFailClosed() {
        assertFalse(service.hasCapability(null, TraklPlatformCapability.PLATFORM_CONFIGURATION_READ));
        assertFalse(service.hasCapability(staff(TraklPlatformStaffRole.PLATFORM_ADMIN), null));
        assertThrows(SecurityException.class,
                () -> service.authorize(null, TraklPlatformCapability.PLATFORM_CONFIGURATION_READ));
        assertDoesNotThrow(() ->
                service.authorize(staff(TraklPlatformStaffRole.PLATFORM_ADMIN),
                        TraklPlatformCapability.CUSTOMER_ACCOUNT_MANAGE));
    }

    private TraklPlatformStaff staff(TraklPlatformStaffRole role) {
        return new TraklPlatformStaff(1, 100, role);
    }
}
