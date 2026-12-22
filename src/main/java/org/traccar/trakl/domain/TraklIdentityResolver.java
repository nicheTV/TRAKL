package org.traccar.trakl.domain;

import org.traccar.storage.StorageException;

import jakarta.inject.Inject;
import java.util.Collection;
import java.util.Set;

/**
 * Resolves an authenticated Traccar principal into an explicit TRAKL identity class.
 *
 * The Traccar administrator flag never establishes platform-staff authority.
 */
public final class TraklIdentityResolver {

    private final TraklIdentityRepository identityRepository;

    @Inject
    public TraklIdentityResolver(TraklIdentityRepository identityRepository) {
        this.identityRepository = identityRepository;
    }

    public Set<Long> resolveActiveCustomerUserIds(Collection<Long> traccarUserIds) {
        return identityRepository.findActiveCustomerUserIds(traccarUserIds);
    }

    public Identity resolve(long traccarUserId, boolean administrator) throws StorageException {
        if (traccarUserId <= 0) {
            return new Identity(Classification.ANONYMOUS, null, null);
        }

        var snapshot = identityRepository.findIdentity(Math.toIntExact(traccarUserId));
        if (snapshot.isEmpty()) {
            return new Identity(administrator
                    ? Classification.UNASSIGNED_ADMIN : Classification.UNASSIGNED_USER, null, null);
        }

        var customerContext = snapshot.get().customerContext();
        var platformStaff = snapshot.get().platformStaff();

        if (customerContext != null && platformStaff != null) {
            return new Identity(Classification.IDENTITY_CONFLICT, customerContext, platformStaff);
        }
        if (customerContext != null) {
            Classification classification = administrator
                    ? Classification.CUSTOMER_ADMIN_FLAGGED : Classification.CUSTOMER;
            return new Identity(classification, customerContext, null);
        }
        if (platformStaff != null) {
            return new Identity(Classification.PLATFORM_STAFF, null, platformStaff);
        }

        return new Identity(administrator
                ? Classification.UNASSIGNED_ADMIN : Classification.UNASSIGNED_USER, null, null);
    }

    public enum Classification {
        ANONYMOUS,
        CUSTOMER,
        CUSTOMER_ADMIN_FLAGGED,
        PLATFORM_STAFF,
        IDENTITY_CONFLICT,
        UNASSIGNED_USER,
        UNASSIGNED_ADMIN
    }

    public record Identity(
            Classification classification,
            TraklCustomerContext customerContext,
            TraklPlatformStaff platformStaff) {
        public boolean hasCustomerContext() {
            return customerContext != null;
        }

        public boolean hasPlatformStaff() {
            return platformStaff != null;
        }
    }
}
