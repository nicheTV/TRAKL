/*
 * Copyright 2026 TRAKL
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.traccar.session;

import io.netty.channel.Channel;
import org.junit.jupiter.api.Test;
import org.traccar.Protocol;
import org.traccar.broadcast.BroadcastService;
import org.traccar.config.Config;
import org.traccar.config.Keys;
import org.traccar.database.DeviceLookupService;
import org.traccar.database.DeviceUpdateManager;
import org.traccar.database.NotificationManager;
import org.traccar.model.Device;
import org.traccar.model.Event;
import org.traccar.model.LogRecord;
import org.traccar.model.Position;
import org.traccar.model.User;
import org.traccar.session.cache.CacheManager;
import org.traccar.storage.Storage;
import org.traccar.storage.StorageException;
import org.traccar.storage.query.Request;
import org.traccar.trakl.domain.TraklOperatorAccessGuard;
import org.traccar.trakl.domain.TraklIdentityResolver;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class ConnectionManagerOperatorAccessTest {

    @Test
    public void initialOperatorStatusLookupFailureDoesNotGrantLiveUpdates() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class))).thenReturn(List.of(device));

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenThrow(new IllegalStateException("membership lookup failed"));
        when(accessGuard.getFleetOperatorUserIds(anyCollection())).thenReturn(Set.of(7L));

        ConnectionManager connectionManager = new ConnectionManager(
                config,
                mock(CacheManager.class),
                storage,
                mock(NotificationManager.class),
                mock(BroadcastService.class),
                mock(DeviceLookupService.class),
                mock(DeviceUpdateManager.class),
                accessGuard);

        ConnectionManager.UpdateListener listener = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(7, listener);

        Position position = new Position();
        position.setDeviceId(101);
        connectionManager.updatePosition(true, position);
        verify(listener, never()).onUpdatePosition(position);

        connectionManager.sendKeepalive();
        connectionManager.updatePosition(true, position);
        verify(listener).onUpdatePosition(position);
    }

    @Test
    public void initialOperatorLookupFailureImmediatelyClosesExistingSubscriptionsAndRecovers() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class)))
                .thenReturn(List.of(device), List.of(device), List.of(device));

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(8)).thenReturn(false);
        when(accessGuard.isFleetOperator(7)).thenThrow(new IllegalStateException("membership lookup failed"));
        when(accessGuard.getFleetOperatorUserIds(anyCollection())).thenReturn(Set.of(7L));

        ConnectionManager connectionManager = new ConnectionManager(
                config,
                mock(CacheManager.class),
                storage,
                mock(NotificationManager.class),
                mock(BroadcastService.class),
                mock(DeviceLookupService.class),
                mock(DeviceUpdateManager.class),
                accessGuard);

        ConnectionManager.UpdateListener existingListener = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(8, existingListener);

        Position position = new Position();
        position.setDeviceId(101);
        connectionManager.updatePosition(true, position);
        verify(existingListener).onUpdatePosition(position);

        connectionManager.addListener(7, mock(ConnectionManager.UpdateListener.class));
        connectionManager.updatePosition(true, position);
        verify(existingListener, times(1)).onUpdatePosition(position);

        connectionManager.sendKeepalive();
        connectionManager.updatePosition(true, position);
        verify(existingListener, times(2)).onUpdatePosition(position);
    }

    @Test
    public void unknownDeviceLogsAreNotBroadcastToFleetOperators() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(true);
        when(config.getBoolean(Keys.DATABASE_REGISTER_UNKNOWN)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class)))
                .thenReturn(List.of(device), List.of(device));

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(true);
        when(accessGuard.isFleetOperator(8)).thenReturn(false);
        when(accessGuard.getFleetOperatorUserIds(anyCollection())).thenReturn(Set.of());

        ConnectionManager connectionManager = new ConnectionManager(
                config,
                mock(CacheManager.class),
                storage,
                mock(NotificationManager.class),
                mock(BroadcastService.class),
                mock(DeviceLookupService.class),
                mock(DeviceUpdateManager.class),
                accessGuard);

        ConnectionManager.UpdateListener operatorListener = mock(ConnectionManager.UpdateListener.class);
        ConnectionManager.UpdateListener customerListener = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(7, operatorListener);
        connectionManager.addListener(8, customerListener);

        Channel channel = mock(Channel.class);
        InetSocketAddress remoteAddress = new InetSocketAddress("127.0.0.1", 12345);
        connectionManager.getDeviceSession(mock(Protocol.class), channel, remoteAddress, "unknown-device");

        LogRecord record = new LogRecord(channel, remoteAddress);
        connectionManager.updateLog(record);

        verify(operatorListener, never()).onUpdateLog(record);
        verify(customerListener).onUpdateLog(record);
    }

    @Test
    public void ordinaryUserSubscriptionsRecoverAfterOperatorRefreshFailure() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class)))
                .thenReturn(List.of(device), List.of(device));

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(8)).thenReturn(false);
        when(accessGuard.getFleetOperatorUserIds(anyCollection()))
                .thenThrow(new IllegalStateException("temporary permission lookup failure"))
                .thenReturn(Set.of());

        ConnectionManager connectionManager = new ConnectionManager(
                config,
                mock(CacheManager.class),
                storage,
                mock(NotificationManager.class),
                mock(BroadcastService.class),
                mock(DeviceLookupService.class),
                mock(DeviceUpdateManager.class),
                accessGuard);

        ConnectionManager.UpdateListener listener = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(8, listener);

        Position position = new Position();
        position.setDeviceId(101);
        connectionManager.updatePosition(true, position);
        verify(listener).onUpdatePosition(position);

        connectionManager.sendKeepalive();
        connectionManager.sendKeepalive();
        connectionManager.updatePosition(true, position);

        verify(listener, times(2)).onUpdatePosition(position);
        verify(listener, times(2)).onKeepalive();
    }

    @Test
    public void permissionInvalidationRefreshFailureImmediatelyClosesSubscriptions() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class)))
                .thenReturn(List.of(device))
                .thenThrow(new StorageException("permission invalidation refresh failed"));

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(true);

        ConnectionManager connectionManager = new ConnectionManager(
                config,
                mock(CacheManager.class),
                storage,
                mock(NotificationManager.class),
                mock(BroadcastService.class),
                mock(DeviceLookupService.class),
                mock(DeviceUpdateManager.class),
                accessGuard);

        ConnectionManager.UpdateListener listener = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(7, listener);

        Position position = new Position();
        position.setDeviceId(101);
        connectionManager.updatePosition(true, position);
        verify(listener).onUpdatePosition(position);

        assertThrows(StorageException.class, () -> connectionManager.invalidatePermission(
                false, User.class, 7, Device.class, 101, false));
        connectionManager.updatePosition(true, position);

        verify(listener, times(1)).onUpdatePosition(position);
    }

    @Test
    public void webNotificationEventsRequireCurrentDeviceSubscription() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class))).thenReturn(List.of(device));

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(true);

        BroadcastService broadcastService = mock(BroadcastService.class);
        ConnectionManager connectionManager = new ConnectionManager(
                config,
                mock(CacheManager.class),
                storage,
                mock(NotificationManager.class),
                broadcastService,
                mock(DeviceLookupService.class),
                mock(DeviceUpdateManager.class),
                accessGuard);

        ConnectionManager.UpdateListener listener = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(7, listener);

        Event authorizedEvent = new Event();
        authorizedEvent.setDeviceId(101);
        Event unauthorizedEvent = new Event();
        unauthorizedEvent.setDeviceId(202);

        connectionManager.updateEvent(false, 7, authorizedEvent);
        connectionManager.updateEvent(false, 7, unauthorizedEvent);
        verify(listener).onUpdateEvent(authorizedEvent);
        verify(listener, never()).onUpdateEvent(unauthorizedEvent);

        connectionManager.updateEvent(true, 7, unauthorizedEvent);
        verify(broadcastService).updateEvent(true, 7, unauthorizedEvent);
        verify(listener, never()).onUpdateEvent(unauthorizedEvent);
    }

    @Test
    public void rapidReconnectRevalidatesOperatorDeviceAccess() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class)))
                .thenReturn(List.of(device), List.of());

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(true);

        ConnectionManager connectionManager = new ConnectionManager(
                config,
                mock(CacheManager.class),
                storage,
                mock(NotificationManager.class),
                mock(BroadcastService.class),
                mock(DeviceLookupService.class),
                mock(DeviceUpdateManager.class),
                accessGuard);

        ConnectionManager.UpdateListener firstListener = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(7, firstListener);

        Position position = new Position();
        position.setDeviceId(101);
        connectionManager.updatePosition(true, position);
        verify(firstListener).onUpdatePosition(position);

        connectionManager.removeListener(7, firstListener);

        // Simulate access being revoked before the user reconnects, without waiting
        // for the periodic listener cleanup cycle.
        ConnectionManager.UpdateListener reconnectedListener = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(7, reconnectedListener);
        connectionManager.updatePosition(true, position);

        verify(accessGuard, times(2)).isFleetOperator(7);
        verify(storage, times(2)).getObjects(eq(Device.class), any(Request.class));
        verify(reconnectedListener, never()).onUpdatePosition(position);
    }

    @Test
    public void connectedOperatorLosesLiveDeviceUpdatesAfterAccessRevocation() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class)))
                .thenReturn(List.of(device), List.of());

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(true);
        when(accessGuard.getFleetOperatorUserIds(anyCollection())).thenReturn(Set.of(7L));

        ConnectionManager connectionManager = new ConnectionManager(
                config,
                mock(CacheManager.class),
                storage,
                mock(NotificationManager.class),
                mock(BroadcastService.class),
                mock(DeviceLookupService.class),
                mock(DeviceUpdateManager.class),
                accessGuard);

        ConnectionManager.UpdateListener listener = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(7, listener);

        Position position = new Position();
        position.setDeviceId(101);
        connectionManager.updatePosition(true, position);
        verify(listener).onUpdatePosition(position);

        // Simulate membership revocation or operator-service entitlement expiry:
        // the authoritative permission query now returns no devices.
        connectionManager.sendKeepalive();
        connectionManager.updatePosition(true, position);

        verify(listener).onKeepalive();
        verify(listener, times(1)).onUpdatePosition(position);
    }

    @Test
    public void connectedOperatorLosesLiveDeviceUpdatesWhenPermissionRefreshFails() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class)))
                .thenReturn(List.of(device));

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(true);
        when(accessGuard.getFleetOperatorUserIds(anyCollection()))
                .thenThrow(new IllegalStateException("permission refresh failed"));

        ConnectionManager connectionManager = new ConnectionManager(
                config,
                mock(CacheManager.class),
                storage,
                mock(NotificationManager.class),
                mock(BroadcastService.class),
                mock(DeviceLookupService.class),
                mock(DeviceUpdateManager.class),
                accessGuard);

        ConnectionManager.UpdateListener listener = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(7, listener);

        Position position = new Position();
        position.setDeviceId(101);
        connectionManager.updatePosition(true, position);
        verify(listener).onUpdatePosition(position);

        when(storage.getObjects(eq(Device.class), any(Request.class)))
                .thenThrow(new StorageException("permission refresh failed"));
        assertDoesNotThrow(connectionManager::sendKeepalive);
        connectionManager.updatePosition(true, position);

        verify(listener).onKeepalive();
        verify(listener, times(1)).onUpdatePosition(position);
    }

    @Test
    public void missedClusterInvalidationIsRecoveredByEachNodePermissionRefresh() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Device device = new Device();
        device.setId(101);

        Storage firstNodeStorage = mock(Storage.class);
        when(firstNodeStorage.getObjects(eq(Device.class), any(Request.class)))
                .thenReturn(List.of(device), List.of());

        Storage secondNodeStorage = mock(Storage.class);
        when(secondNodeStorage.getObjects(eq(Device.class), any(Request.class)))
                .thenReturn(List.of(device), List.of());

        TraklOperatorAccessGuard firstNodeGuard = mock(TraklOperatorAccessGuard.class);
        when(firstNodeGuard.isFleetOperator(7)).thenReturn(true);
        when(firstNodeGuard.getFleetOperatorUserIds(anyCollection())).thenReturn(Set.of(7L));

        TraklOperatorAccessGuard secondNodeGuard = mock(TraklOperatorAccessGuard.class);
        when(secondNodeGuard.isFleetOperator(7)).thenReturn(true);
        when(secondNodeGuard.getFleetOperatorUserIds(anyCollection())).thenReturn(Set.of(7L));

        BroadcastService firstNodeBroadcast = mock(BroadcastService.class);
        BroadcastService secondNodeBroadcast = mock(BroadcastService.class);
        ConnectionManager firstNode = new ConnectionManager(
                config, mock(CacheManager.class), firstNodeStorage, mock(NotificationManager.class),
                firstNodeBroadcast, mock(DeviceLookupService.class), mock(DeviceUpdateManager.class), firstNodeGuard);
        ConnectionManager secondNode = new ConnectionManager(
                config, mock(CacheManager.class), secondNodeStorage, mock(NotificationManager.class),
                secondNodeBroadcast, mock(DeviceLookupService.class), mock(DeviceUpdateManager.class),
                secondNodeGuard);

        ConnectionManager.UpdateListener firstListener = mock(ConnectionManager.UpdateListener.class);
        ConnectionManager.UpdateListener secondListener = mock(ConnectionManager.UpdateListener.class);
        firstNode.addListener(7, firstListener);
        secondNode.addListener(7, secondListener);

        Position position = new Position();
        position.setDeviceId(101);
        firstNode.updatePosition(true, position);
        secondNode.updatePosition(true, position);
        verify(firstListener).onUpdatePosition(position);
        verify(secondListener).onUpdatePosition(position);

        // Node one receives the local invalidation; node two deliberately misses
        // the cluster message and must recover from its own authoritative refresh.
        firstNode.invalidatePermission(false, User.class, 7, Device.class, 101, false);

        secondNode.sendKeepalive();
        secondNode.updatePosition(true, position);

        verify(secondListener).onKeepalive();
        verify(secondListener, times(1)).onUpdatePosition(position);
        verify(secondNodeStorage, times(2)).getObjects(eq(Device.class), any(Request.class));
    }


    @Test
    public void connectedCustomerIdentityRevocationClosesAllSocketsAndRemovesSubscriptions() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class))).thenReturn(List.of(device));

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(false);
        when(accessGuard.isFleetOperator(8)).thenReturn(false);
        when(accessGuard.getFleetOperatorUserIds(anyCollection())).thenReturn(Set.of());

        TraklIdentityResolver identityResolver = mock(TraklIdentityResolver.class);
        when(identityResolver.resolveActiveCustomerUserIds(anyCollection())).thenReturn(Set.of(8L));

        ConnectionManager connectionManager = new ConnectionManager(
                config, mock(CacheManager.class), storage, mock(NotificationManager.class),
                mock(BroadcastService.class), mock(DeviceLookupService.class), mock(DeviceUpdateManager.class),
                accessGuard, identityResolver);

        ConnectionManager.UpdateListener revokedFirstSocket = mock(ConnectionManager.UpdateListener.class);
        ConnectionManager.UpdateListener revokedSecondSocket = mock(ConnectionManager.UpdateListener.class);
        ConnectionManager.UpdateListener activeSocket = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(7, revokedFirstSocket);
        connectionManager.addListener(7, revokedSecondSocket);
        connectionManager.addListener(8, activeSocket);

        connectionManager.sendKeepalive();

        verify(revokedFirstSocket).onRevokeIdentity();
        verify(revokedSecondSocket).onRevokeIdentity();
        verify(activeSocket, never()).onRevokeIdentity();

        Position position = new Position();
        position.setDeviceId(101);
        connectionManager.updatePosition(true, position);
        verify(revokedFirstSocket, never()).onUpdatePosition(position);
        verify(revokedSecondSocket, never()).onUpdatePosition(position);
        verify(activeSocket).onUpdatePosition(position);
    }

    @Test
    public void identityBatchLookupFailureClosesEveryConnectedCustomerSocket() throws Exception {
        Config config = mock(Config.class);
        when(config.getLong(Keys.STATUS_TIMEOUT)).thenReturn(300L);
        when(config.getBoolean(Keys.WEB_SHOW_UNKNOWN_DEVICES)).thenReturn(false);

        Storage storage = mock(Storage.class);
        Device device = new Device();
        device.setId(101);
        when(storage.getObjects(eq(Device.class), any(Request.class))).thenReturn(List.of(device));

        TraklOperatorAccessGuard accessGuard = mock(TraklOperatorAccessGuard.class);
        when(accessGuard.isFleetOperator(7)).thenReturn(false);
        when(accessGuard.isFleetOperator(8)).thenReturn(false);

        TraklIdentityResolver identityResolver = mock(TraklIdentityResolver.class);
        when(identityResolver.resolveActiveCustomerUserIds(anyCollection()))
                .thenThrow(new IllegalStateException("identity store unavailable"));

        ConnectionManager connectionManager = new ConnectionManager(
                config, mock(CacheManager.class), storage, mock(NotificationManager.class),
                mock(BroadcastService.class), mock(DeviceLookupService.class), mock(DeviceUpdateManager.class),
                accessGuard, identityResolver);

        ConnectionManager.UpdateListener firstSocket = mock(ConnectionManager.UpdateListener.class);
        ConnectionManager.UpdateListener secondSocket = mock(ConnectionManager.UpdateListener.class);
        connectionManager.addListener(7, firstSocket);
        connectionManager.addListener(8, secondSocket);

        assertDoesNotThrow(connectionManager::sendKeepalive);

        verify(firstSocket).onRevokeIdentity();
        verify(secondSocket).onRevokeIdentity();

        Position position = new Position();
        position.setDeviceId(101);
        connectionManager.updatePosition(true, position);
        verify(firstSocket, never()).onUpdatePosition(position);
        verify(secondSocket, never()).onUpdatePosition(position);
        verify(accessGuard, never()).getFleetOperatorUserIds(anyCollection());
    }

}
