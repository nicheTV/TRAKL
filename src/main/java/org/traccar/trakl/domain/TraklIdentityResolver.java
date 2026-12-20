package org.traccar.trakl.domain;

import org.traccar.storage.StorageException;

import jakarta.inject.Inject;

/**
 * Resolves the authenticated Traccar principal into an explicit TRAKL identity class.
 *
 * A Traccar administrator flag is descriptive legacy account state only; it never
 * establishes platform-staff authority.
 */
public final class TraklIdentityResolver {

    private final CustomerContextRepository customerContextRepository;

    @Inject
    public TraklIdentityResolver(CustomerContextRepository customerContextRepository) {
        this.customerContextRepository = customerContextRepository;
    }

    public Identity resolve(long traccarUserId, boolean administrator) throws StorageException {
        if (traccarUserId <= 0) {
            return new Identity(Classification.ANONYMOUS, null);
        }

        var customerContext = customerContextRepository.findActiveContext(Math.toIntExact(traccarUserId));
        if (customerContext.isPresent()) {
            Classification classification = administrator
                    ? Classification.CUSTOMER_ADMIN_FLAGGED : Classification.CUSTOMER;
            return new Identity(classification, customerContext.get());
        }

        return new Identity(administrator
                ? Classification.UNASSIGNED_ADMIN : Classification.UNASSIGNED_USER, null);
    }

    public enum Classification {
        ANONYMOUS,
        UNRESOLVED_PRINCIPAL,
        CUSTOMER,
        CUSTOMER_ADMIN_FLAGGED,
        UNASSIGNED_USER,
        UNASSIGNED_ADMIN
    }

    public record Identity(Classification classification, TraklCustomerContext customerContext) {
        public boolean hasCustomerContext() {
            return customerContext != null;
        }
    }
}
