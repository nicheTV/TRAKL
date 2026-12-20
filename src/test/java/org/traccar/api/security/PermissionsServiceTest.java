package org.traccar.api.security;

import org.junit.jupiter.api.Test;
import org.traccar.model.User;
import org.traccar.storage.Storage;
import org.traccar.storage.query.Request;
import org.traccar.trakl.domain.TraklOperatorAccessGuard;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class PermissionsServiceTest {

    @Test
    public void fleetOperatorCannotAccessAnotherUserEvenWithAdministratorFlag() throws Exception {
        Storage storage = mock(Storage.class);
        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        User actor = new User();
        actor.setAdministrator(true);
        when(storage.getObject(eq(User.class), any(Request.class))).thenReturn(actor);
        when(accessGuard.isFleetOperator(7)).thenReturn(true);

        PermissionsService permissionsService = new PermissionsService(storage, accessGuard);

        assertThrows(SecurityException.class, () -> permissionsService.checkUser(7, 9));
    }

    @Test
    public void ordinaryNonAdminDoesNotNeedOperatorMembershipLookup() throws Exception {
        Storage storage = mock(Storage.class);
        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        User actor = new User();
        actor.setAdministrator(false);
        when(storage.getObject(eq(User.class), any(Request.class))).thenReturn(actor);

        PermissionsService permissionsService = new PermissionsService(storage, accessGuard);

        assertTrue(permissionsService.notAdmin(7));
        verify(accessGuard, never()).isFleetOperator(7);
    }

    @Test
    public void fleetOperatorCannotQueryDeviceAssociatedResourcesEvenWithAdministratorFlag() {
        Storage storage = mock(Storage.class);
        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(true);

        PermissionsService permissionsService = new PermissionsService(storage, accessGuard);

        assertThrows(SecurityException.class, () -> permissionsService.checkDeviceAssociationAccess(7));
    }

    @Test
    public void nonOperatorCanQueryDeviceAssociatedResources() {
        Storage storage = mock(Storage.class);
        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(false);

        PermissionsService permissionsService = new PermissionsService(storage, accessGuard);

        assertDoesNotThrow(() -> permissionsService.checkDeviceAssociationAccess(7));
    }

    @Test
    public void fleetOperatorAdministratorCannotBypassUserRestrictions() throws Exception {
        Storage storage = mock(Storage.class);
        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        User actor = new User();
        actor.setAdministrator(true);
        when(storage.getObject(eq(User.class), any(Request.class))).thenReturn(actor);
        when(accessGuard.isFleetOperator(7)).thenReturn(true);

        PermissionsService permissionsService = new PermissionsService(storage, accessGuard);

        assertThrows(SecurityException.class, () -> permissionsService.checkRestriction(7, restrictions -> true));
    }

    @Test
    public void nonOperatorAdministratorRetainsRestrictionBypass() throws Exception {
        Storage storage = mock(Storage.class);
        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        User actor = new User();
        actor.setAdministrator(true);
        when(storage.getObject(eq(User.class), any(Request.class))).thenReturn(actor);
        when(accessGuard.isFleetOperator(7)).thenReturn(false);

        PermissionsService permissionsService = new PermissionsService(storage, accessGuard);

        assertDoesNotThrow(() -> permissionsService.checkRestriction(7, restrictions -> true));
    }

    @Test
    public void nonOperatorAdministratorRetainsCrossUserAccess() throws Exception {
        Storage storage = mock(Storage.class);
        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        User actor = new User();
        actor.setAdministrator(true);
        when(storage.getObject(eq(User.class), any(Request.class))).thenReturn(actor);
        when(accessGuard.isFleetOperator(7)).thenReturn(false);

        PermissionsService permissionsService = new PermissionsService(storage, accessGuard);

        assertDoesNotThrow(() -> permissionsService.checkUser(7, 9));
    }

}
