package org.traccar.trakl.domain;

import org.traccar.model.User;
import org.traccar.storage.Storage;
import org.traccar.storage.StorageException;
import org.traccar.storage.query.Columns;
import org.traccar.storage.query.Condition;
import org.traccar.storage.query.Request;

import jakarta.inject.Inject;

/**
 * Resolves the authenticated Traccar principal into an explicit TRAKL identity class.
 *
 * A Traccar administrator flag is descriptive legacy account state only; it never
 * establishes platform-staff authority.
 */
public final class TraklIdentityResolver {

    private final Storage storage;
    private final CustomerContextRepository customerContextRepository;

    @Inject
    public TraklIdentityResolver(Storage storage, CustomerContextRepository customerContextRepository) {
        this.storage = storage;
        this.customerContextRepository = customerContextRepository;
    }

    public Identity resolve(long traccarUserId) throws StorageException {
        if (traccarUserId <= 0) {
            return new Identity(Classification.ANONYMOUS, null);
        }

        User user = storage.getObject(User.class, new Request(
                new Columns.All(), new Condition.Equals("id", traccarUserId)));
        if (user == null) {
            return new Identity(Classification.UNRESOLVED_PRINCIPAL, null);
        }

        var customerContext = customerContextRepository.findActiveContext(Math.toIntExact(traccarUserId));
        if (customerContext.isPresent()) {
            Classification classification = user.getAdministrator()
                    ? Classification.CUSTOMER_ADMIN_FLAGGED : Classification.CUSTOMER;
            return new Identity(classification, customerContext.get());
        }

        return new Identity(user.getAdministrator()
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
