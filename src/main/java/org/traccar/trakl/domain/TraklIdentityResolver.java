package org.traccar.trakl.domain;

import org.traccar.storage.StorageException;

import jakarta.inject.Inject;

/**
 * Resolves an authenticated Traccar principal into an explicit TRAKL identity class.
 *
 * The Traccar administrator flag never establishes platform-staff authority.
 */
public final class TraklIdentityResolver {

    private final CustomerContextRepository customerContextRepository;
    private final PlatformStaffRepository platformStaffRepository;

    @Inject
    public TraklIdentityResolver(
            CustomerContextRepository customerContextRepository,
            PlatformStaffRepository platformStaffRepository) {
        this.customerContextRepository = customerContextRepository;
        this.platformStaffRepository = platformStaffRepository;
    }

    public Identity resolve(long traccarUserId, boolean administrator) throws StorageException {
        if (traccarUserId <= 0) {
            return new Identity(Classification.ANONYMOUS, null, null);
        }

        int userId = Math.toIntExact(traccarUserId);
        var customerContext = customerContextRepository.findActiveContext(userId);
        var platformStaff = platformStaffRepository.findActiveStaff(userId);

        if (customerContext.isPresent() && platformStaff.isPresent()) {
            return new Identity(Classification.IDENTITY_CONFLICT, customerContext.get(), platformStaff.get());
        }
        if (customerContext.isPresent()) {
            Classification classification = administrator
                    ? Classification.CUSTOMER_ADMIN_FLAGGED : Classification.CUSTOMER;
            return new Identity(classification, customerContext.get(), null);
        }
        if (platformStaff.isPresent()) {
            return new Identity(Classification.PLATFORM_STAFF, null, platformStaff.get());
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
