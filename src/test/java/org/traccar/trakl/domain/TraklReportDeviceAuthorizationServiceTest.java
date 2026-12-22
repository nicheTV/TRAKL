package org.traccar.trakl.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.traccar.model.Device;
import org.traccar.model.Group;
import org.traccar.storage.Storage;
import org.traccar.storage.query.Request;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class TraklReportDeviceAuthorizationServiceTest {

    private Storage storage;
    private TraklReportDeviceAuthorizationRepository repository;
    private TraklReportDeviceAuthorizationService service;

    @BeforeEach
    public void setUp() throws Exception {
        storage = mock(Storage.class);
        repository = mock(TraklReportDeviceAuthorizationRepository.class);
        service = new TraklReportDeviceAuthorizationService(storage, repository);

        Device first = device(11);
        Device second = device(22);
        Device third = device(33);
        when(storage.getObjects(eq(Device.class), any(Request.class)))
                .thenReturn(List.of(first, second, third));
        when(storage.getObjects(eq(Group.class), any(Request.class))).thenReturn(List.of());
    }

    @Test
    public void reportSelectionIsIntersectionOfTraccarAndTraklPermissions() throws Exception {
        TraklCustomerContext context = new TraklCustomerContext(
                1, 2, 100, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);
        when(repository.findAuthorizedDeviceIds(context)).thenReturn(Set.of(11L, 33L, 44L));

        Set<Long> result = service.findAuthorizedDeviceIds(
                context, 100, List.of(11L, 22L, 44L), List.of());

        assertEquals(Set.of(11L), result);
    }

    @Test
    public void emptyTraccarSelectionDoesNotQueryTraklOrExpandScope() throws Exception {
        TraklCustomerContext context = new TraklCustomerContext(
                1, 2, 100, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);

        Set<Long> result = service.findAuthorizedDeviceIds(context, 100, List.of(99L), List.of());

        assertEquals(Set.of(), result);
    }

    @Test
    public void mismatchedTraccarIdentityIsRejectedBeforeStorageAccess() {
        TraklCustomerContext context = new TraklCustomerContext(
                1, 2, 100, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);

        org.junit.jupiter.api.Assertions.assertThrows(SecurityException.class,
                () -> service.findAuthorizedDeviceIds(context, 101, List.of(11L), List.of()));
    }

    private static Device device(long id) {
        Device device = new Device();
        device.setId(id);
        return device;
    }
}
