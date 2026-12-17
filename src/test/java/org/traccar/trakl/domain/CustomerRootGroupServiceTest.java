package org.traccar.trakl.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.traccar.model.Group;
import org.traccar.storage.Storage;
import org.traccar.storage.query.Request;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class CustomerRootGroupServiceTest {

    private static final long CUSTOMER_ID = 42;
    private static final String CUSTOMER_MARKER = "traklCustomerId";

    private Storage storage;
    private CustomerRootGroupRepository repository;
    private CustomerRootGroupService service;

    @BeforeEach
    public void setUp() {
        storage = mock(Storage.class);
        repository = mock(CustomerRootGroupRepository.class);
        service = new CustomerRootGroupService(storage, repository);
    }

    @Test
    public void testCreatesRootGroupForNewCustomer() throws Exception {
        when(storage.getObjectsStream(eq(Group.class), any(Request.class))).thenReturn(Stream.empty());
        when(repository.ensureRootGroup(eq(CUSTOMER_ID), any())).thenAnswer(invocation -> {
            CustomerRootGroupRepository.RootGroupProvisioner provisioner = invocation.getArgument(1);
            return provisioner.ensureRootGroup(null);
        });
        when(storage.addObject(any(Group.class), any(Request.class))).thenAnswer(invocation -> {
            Group created = invocation.getArgument(0);
            assertEquals(0, created.getGroupId());
            assertEquals(CUSTOMER_ID, created.getLong(CUSTOMER_MARKER));
            Group persisted = new Group();
            persisted.setId(101);
            persisted.setGroupId(created.getGroupId());
            persisted.set(CUSTOMER_MARKER, created.getLong(CUSTOMER_MARKER));
            when(storage.getObject(eq(Group.class), any(Request.class))).thenReturn(persisted);
            return 101L;
        });

        assertEquals(101, service.ensureRootGroup(CUSTOMER_ID, "Customer 42"));
        verify(storage).addObject(any(Group.class), any(Request.class));
        verify(storage).getObject(eq(Group.class), any(Request.class));
    }

    @Test
    public void testReusesExistingValidRootGroup() throws Exception {
        Group existing = group(202, CUSTOMER_ID, 0);
        when(storage.getObjectsStream(eq(Group.class), any(Request.class))).thenReturn(Stream.of(existing));
        when(repository.ensureRootGroup(eq(CUSTOMER_ID), any())).thenAnswer(invocation -> {
            CustomerRootGroupRepository.RootGroupProvisioner provisioner = invocation.getArgument(1);
            return provisioner.ensureRootGroup(null);
        });

        assertEquals(202, service.ensureRootGroup(CUSTOMER_ID, "Customer 42"));
        verify(storage, never()).addObject(any(Group.class), any(Request.class));
    }

    @Test
    public void testRejectsDuplicateCustomerMarkers() throws Exception {
        Group first = group(301, CUSTOMER_ID, 0);
        Group second = group(302, CUSTOMER_ID, 0);
        when(storage.getObjectsStream(eq(Group.class), any(Request.class)))
                .thenReturn(Stream.of(first, second));
        when(repository.ensureRootGroup(eq(CUSTOMER_ID), any())).thenAnswer(invocation -> {
            CustomerRootGroupRepository.RootGroupProvisioner provisioner = invocation.getArgument(1);
            return provisioner.ensureRootGroup(null);
        });

        assertThrows(SecurityException.class, () -> service.ensureRootGroup(CUSTOMER_ID, "Customer 42"));
        verify(storage, never()).addObject(any(Group.class), any(Request.class));
    }

    @Test
    public void testReusesRegisteredValidRootGroup() throws Exception {
        Group registered = group(350, CUSTOMER_ID, 0);
        when(storage.getObjectsStream(eq(Group.class), any(Request.class))).thenReturn(Stream.of(registered));
        when(repository.ensureRootGroup(eq(CUSTOMER_ID), any())).thenAnswer(invocation -> {
            CustomerRootGroupRepository.RootGroupProvisioner provisioner = invocation.getArgument(1);
            return provisioner.ensureRootGroup(350);
        });

        assertEquals(350, service.ensureRootGroup(CUSTOMER_ID, "Customer 42"));
        verify(storage, never()).addObject(any(Group.class), any(Request.class));
    }

    @Test
    public void testRejectsRegisteredGroupWithWrongOwner() throws Exception {
        Group otherCustomerGroup = group(401, CUSTOMER_ID + 1, 0);
        when(storage.getObjectsStream(eq(Group.class), any(Request.class)))
                .thenReturn(Stream.of(otherCustomerGroup));
        when(repository.ensureRootGroup(eq(CUSTOMER_ID), any())).thenAnswer(invocation -> {
            CustomerRootGroupRepository.RootGroupProvisioner provisioner = invocation.getArgument(1);
            return provisioner.ensureRootGroup(401);
        });

        assertThrows(SecurityException.class, () -> service.ensureRootGroup(CUSTOMER_ID, "Customer 42"));
    }

    @Test
    public void testRejectsOwnedGroupThatIsNotRootLevel() throws Exception {
        Group nested = group(501, CUSTOMER_ID, 99);
        when(storage.getObjectsStream(eq(Group.class), any(Request.class))).thenReturn(Stream.of(nested));
        when(repository.ensureRootGroup(eq(CUSTOMER_ID), any())).thenAnswer(invocation -> {
            CustomerRootGroupRepository.RootGroupProvisioner provisioner = invocation.getArgument(1);
            return provisioner.ensureRootGroup(null);
        });

        assertThrows(SecurityException.class, () -> service.ensureRootGroup(CUSTOMER_ID, "Customer 42"));
        assertTrue(nested.getGroupId() != 0);
    }

    private static Group group(long id, long customerId, long parentId) {
        Group group = new Group();
        group.setId(id);
        group.setGroupId(parentId);
        group.set(CUSTOMER_MARKER, customerId);
        return group;
    }

}
