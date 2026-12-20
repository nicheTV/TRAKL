/*
 * Copyright 2015 - 2026 Anton Tananaev (anton@traccar.org)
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
package org.traccar.database;

import org.junit.jupiter.api.Test;
import org.traccar.config.Config;
import org.traccar.config.Keys;
import org.traccar.model.Device;
import org.traccar.model.Event;
import org.traccar.model.Notification;
import org.traccar.model.Position;
import org.traccar.model.User;
import org.traccar.notification.NotificatorManager;
import org.traccar.notificators.Notificator;
import org.traccar.session.cache.CacheManager;
import org.traccar.storage.Storage;
import org.traccar.trakl.domain.TraklOperatorAccessGuard;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationManagerTest {

    @Test
    void fleetOperatorsDoNotReceiveNotifications() throws Exception {
        var fixture = new Fixture(7);
        when(fixture.operatorAccessGuard.getFleetOperatorUserIds(any())).thenReturn(Set.of(7L));

        fixture.manager.updateEvents(fixture.events());

        verify(fixture.operatorAccessGuard).getFleetOperatorUserIds(java.util.List.of(7L));
        verify(fixture.notificatorManager, never()).getNotificator("web");
    }

    @Test
    void ordinaryUsersContinueToReceiveNotifications() throws Exception {
        var fixture = new Fixture(8);
        var notificator = mock(Notificator.class);
        when(fixture.operatorAccessGuard.getFleetOperatorUserIds(any())).thenReturn(Set.of());
        when(fixture.notificatorManager.getNotificator("web")).thenReturn(notificator);
        when(notificator.sendAsync(any(Notification.class), any(User.class), any(Event.class), any(Position.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        fixture.manager.updateEvents(fixture.events());

        verify(fixture.notificatorManager).getNotificator("web");
        verify(notificator).sendAsync(fixture.notification, fixture.user, fixture.event, null);
    }

    @Test
    void operatorLookupFailureSkipsNotificationDelivery() throws Exception {
        var fixture = new Fixture(7);
        when(fixture.operatorAccessGuard.getFleetOperatorUserIds(any()))
                .thenThrow(new IllegalStateException("database unavailable"));

        fixture.manager.updateEvents(fixture.events());

        verify(fixture.notificatorManager, never()).getNotificator("web");
    }

    private static class Fixture {

        private final Storage storage = mock(Storage.class);
        private final CacheManager cacheManager = mock(CacheManager.class);
        private final NotificatorManager notificatorManager = mock(NotificatorManager.class);
        private final TraklOperatorAccessGuard operatorAccessGuard = mock(TraklOperatorAccessGuard.class);
        private final Event event = new Event("test", 101);
        private final Notification notification = mock(Notification.class);
        private final User user = mock(User.class);
        private final NotificationManager manager;

        Fixture(long userId) throws Exception {
            Config config = mock(Config.class);
            when(config.getLong(Keys.NOTIFICATOR_TIME_THRESHOLD)).thenReturn(60_000L);
            manager = new NotificationManager(
                    config, storage, cacheManager, null, notificatorManager, null, operatorAccessGuard);

            event.setEventTime(new Date());
            when(notification.getId()).thenReturn(12L);
            when(notification.getType()).thenReturn("test");
            when(notification.getNotificatorsTypes()).thenReturn(Set.of("web"));
            when(user.getId()).thenReturn(userId);
            when(user.getDisabled()).thenReturn(false);
            Device device = mock(Device.class);
            when(device.getUniqueId()).thenReturn("test-device");
            when(cacheManager.getDeviceNotifications(101)).thenReturn(Set.of(notification));
            when(cacheManager.getNotificationUsers(12, 101)).thenReturn(Set.of(user));
            when(cacheManager.getObject(Device.class, 101)).thenReturn(device);
            when(cacheManager.withDevice(eq(101L), any())).thenAnswer(invocation -> {
                Callable<?> action = invocation.getArgument(1);
                try {
                    return action.call();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }

        Map<Event, Position> events() {
            Map<Event, Position> events = new HashMap<>();
            events.put(event, null);
            return events;
        }
    }
}
