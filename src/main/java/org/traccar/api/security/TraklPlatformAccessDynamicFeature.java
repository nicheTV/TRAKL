package org.traccar.api.security;

import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklPlatformAuthorizationService;

import jakarta.inject.Inject;
import jakarta.ws.rs.container.DynamicFeature;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.FeatureContext;
import jakarta.ws.rs.ext.Provider;

/**
 * Registers the platform guard only for methods or resource classes explicitly
 * annotated with a capability. Dynamic registration avoids binding one fixed
 * annotation value to every capability.
 */
@Provider
public final class TraklPlatformAccessDynamicFeature implements DynamicFeature {

    private final TraklIdentityResolver identityResolver;
    private final TraklPlatformAuthorizationService authorizationService;

    @Inject
    public TraklPlatformAccessDynamicFeature(
            TraklIdentityResolver identityResolver,
            TraklPlatformAuthorizationService authorizationService) {
        this.identityResolver = identityResolver;
        this.authorizationService = authorizationService;
    }

    @Override
    public void configure(ResourceInfo resourceInfo, FeatureContext context) {
        boolean methodProtected = resourceInfo.getResourceMethod().isAnnotationPresent(TraklPlatformAccess.class);
        boolean classProtected = resourceInfo.getResourceClass().isAnnotationPresent(TraklPlatformAccess.class);
        if (methodProtected || classProtected) {
            TraklPlatformAccess access = resourceInfo.getResourceMethod().getAnnotation(TraklPlatformAccess.class);
            if (access == null) {
                access = resourceInfo.getResourceClass().getAnnotation(TraklPlatformAccess.class);
            }
            context.register(new TraklPlatformAccessFilter(identityResolver, authorizationService, access.value()));
        }
    }
}
