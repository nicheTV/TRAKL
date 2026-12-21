package org.traccar.api.security;

import org.traccar.trakl.domain.TraklPlatformCapability;

import jakarta.ws.rs.NameBinding;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a route that requires an explicitly enrolled platform staff identity
 * with the requested capability. Unannotated routes are not affected.
 */
@NameBinding
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface TraklPlatformAccess {
    TraklPlatformCapability value();
}
