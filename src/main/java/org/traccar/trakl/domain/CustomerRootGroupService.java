package org.traccar.trakl.domain;

import jakarta.inject.Inject;

import org.traccar.model.Group;
import org.traccar.storage.Storage;
import org.traccar.storage.StorageException;
import org.traccar.storage.query.Columns;
import org.traccar.storage.query.Condition;
import org.traccar.storage.query.Request;

import java.util.ArrayList;
import java.util.List;

public final class CustomerRootGroupService {

    private static final String CUSTOMER_MARKER = "traklCustomerId";

    private final Storage storage;
    private final CustomerRootGroupRepository repository;

    @Inject
    public CustomerRootGroupService(Storage storage, CustomerRootGroupRepository repository) {
        this.storage = storage;
        this.repository = repository;
    }

    public int ensureRootGroup(long customerId, String displayName) throws Exception {
        if (customerId <= 0 || displayName == null || displayName.isBlank() || displayName.length() > 128) {
            throw new IllegalArgumentException("Invalid TRAKL customer root group details");
        }
        return repository.ensureRootGroup(customerId, registeredGroupId ->
                findOrCreateRootGroup(customerId, displayName, registeredGroupId));
    }

    private int findOrCreateRootGroup(long customerId, String displayName, Integer registeredGroupId)
            throws StorageException {
        List<Group> groups = new ArrayList<>();
        try (var stream = storage.getObjectsStream(Group.class, new Request(new Columns.All()))) {
            stream.forEach(groups::add);
        }

        List<Group> ownedGroups = groups.stream()
                .filter(group -> group.getLong(CUSTOMER_MARKER) == customerId)
                .toList();

        if (registeredGroupId != null) {
            Group registeredGroup = groups.stream()
                    .filter(group -> group.getId() == registeredGroupId)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException(
                            "Registered TRAKL root group is missing from Traccar"));
            verifyOwnedRootGroup(registeredGroup, customerId);
            if (ownedGroups.size() != 1 || ownedGroups.get(0).getId() != registeredGroupId) {
                throw new SecurityException("TRAKL customer has duplicate or conflicting root group markers");
            }
            return registeredGroupId;
        }

        if (ownedGroups.size() > 1) {
            throw new SecurityException("Multiple Traccar groups claim the same TRAKL customer");
        }
        if (ownedGroups.size() == 1) {
            Group existingGroup = ownedGroups.get(0);
            verifyOwnedRootGroup(existingGroup, customerId);
            return Math.toIntExact(existingGroup.getId());
        }

        Group group = new Group();
        group.setName(displayName);
        group.setGroupId(0);
        group.set(CUSTOMER_MARKER, customerId);
        long createdId = storage.addObject(group, new Request(new Columns.Exclude("id")));
        if (createdId <= 0 || createdId > Integer.MAX_VALUE) {
            throw new IllegalStateException("Traccar returned an invalid customer root group ID");
        }
        Group persistedGroup = storage.getObject(Group.class, new Request(
                new Columns.All(), new Condition.Equals("id", createdId)));
        if (persistedGroup == null) {
            throw new IllegalStateException("Created TRAKL customer root group could not be reloaded");
        }
        verifyOwnedRootGroup(persistedGroup, customerId);
        return (int) createdId;
    }

    private static void verifyOwnedRootGroup(Group group, long customerId) {
        if (group.getGroupId() != 0 || group.getLong(CUSTOMER_MARKER) != customerId) {
            throw new SecurityException("Traccar group ownership marker or root hierarchy does not match");
        }
    }
}
