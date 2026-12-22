package org.traccar.trakl.domain;

import org.traccar.helper.model.DeviceUtil;
import org.traccar.model.Device;
import org.traccar.storage.Storage;
import org.traccar.storage.StorageException;

import jakarta.inject.Inject;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

public final class TraklReportDeviceAuthorizationService {

    private final Storage storage;
    private final TraklReportDeviceAuthorizationRepository repository;

    @Inject
    public TraklReportDeviceAuthorizationService(
            Storage storage, TraklReportDeviceAuthorizationRepository repository) {
        this.storage = storage;
        this.repository = repository;
    }

    public Set<Long> findAuthorizedDeviceIds(
            TraklCustomerContext context, long traccarUserId,
            Collection<Long> requestedDeviceIds, Collection<Long> requestedGroupIds) throws StorageException {
        if (context == null || context.traccarUserId() != traccarUserId) {
            throw new SecurityException("Report identity does not match the active TRAKL customer context");
        }

        // Preserve Traccar's existing direct-device and group-hierarchy permission expansion.
        Set<Long> traccarPermittedIds = DeviceUtil.getAccessibleDevices(
                        storage, traccarUserId, requestedDeviceIds, requestedGroupIds).stream()
                .map(Device::getId)
                .collect(Collectors.toSet());
        if (traccarPermittedIds.isEmpty()) {
            return Set.of();
        }

        Set<Long> traklPermittedIds = repository.findAuthorizedDeviceIds(context);
        return traccarPermittedIds.stream()
                .filter(traklPermittedIds::contains)
                .collect(Collectors.toUnmodifiableSet());
    }
}
