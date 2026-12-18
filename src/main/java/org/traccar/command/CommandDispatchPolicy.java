package org.traccar.command;

/**
 * Application policy hook for validating command dispatch to a device.
 */
public interface CommandDispatchPolicy {

    void checkDispatchAllowed(long deviceId);

}
