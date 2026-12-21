package org.traccar.api.security;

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

    @Override
    public void configure(ResourceInfo resourceInfo, FeatureContext context) {
        boolean methodProtected = resourceInfo.getResourceMethod().isAnnotationPresent(TraklPlatformAccess.class);
        boolean classProtected = resourceInfo.getResourceClass().isAnnotationPresent(TraklPlatformAccess.class);
        if (methodProtected || classProtected) {
            context.register(TraklPlatformAccessFilter.class);
        }
    }
}
