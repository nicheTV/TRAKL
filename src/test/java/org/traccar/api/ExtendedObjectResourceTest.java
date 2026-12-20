package org.traccar.api;

import org.junit.jupiter.api.Test;
import org.traccar.api.security.PermissionsService;
import org.traccar.model.Geofence;
import org.traccar.storage.Storage;
import org.traccar.trakl.domain.TraklOperatorAccessGuard;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ExtendedObjectResourceTest {

    @Test
    public void fleetOperatorCannotUseDeviceIdToReadAssociatedResources() {
        Storage storage = mock(Storage.class);
        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(true);
        PermissionsService permissionsService = new PermissionsService(storage, accessGuard);

        TestGeofenceResource resource = new TestGeofenceResource(permissionsService);

        assertThrows(SecurityException.class,
                () -> resource.get(false, 0, 0, 101, false, 0, 0, null));
    }

    private static final class TestGeofenceResource extends ExtendedObjectResource<Geofence> {

        private TestGeofenceResource(PermissionsService permissionsService) {
            super(Geofence.class, "name", List.of("name"));
            this.permissionsService = permissionsService;
        }

        @Override
        protected long getUserId() {
            return 7;
        }

    }

}
