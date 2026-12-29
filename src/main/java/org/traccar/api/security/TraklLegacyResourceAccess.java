package org.traccar.api.security;

import jakarta.ws.rs.NameBinding;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Restricts inherited Traccar resource routes to ordinary, unassigned Traccar users.
 * TRAKL customers and platform identities require a separately approved capability boundary.
 */
@NameBinding
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface TraklLegacyResourceAccess {
}
