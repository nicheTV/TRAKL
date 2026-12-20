/*
 * Copyright 2023 - 2026 Anton Tananaev (anton@traccar.org)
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
package org.traccar.broadcast;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.traccar.config.Config;
import org.traccar.config.Keys;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPubSub;
import redis.clients.jedis.exceptions.JedisException;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class RedisBroadcastService extends BaseBroadcastService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RedisBroadcastService.class);

    private static final long INITIAL_RETRY_DELAY_MILLIS = 1_000;
    private static final long MAX_RETRY_DELAY_MILLIS = 30_000;

    private final ObjectMapper objectMapper;
    private final ExecutorService executorService;
    private final String redisUrl;
    private final String channel = "traccar";
    private final String id = UUID.randomUUID().toString();
    private final JedisPool publisherPool;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean started = new AtomicBoolean();

    private volatile Jedis subscriber;
    private volatile Future<?> receiverFuture;

    public RedisBroadcastService(
            Config config, ExecutorService executorService, ObjectMapper objectMapper) throws IOException {
        this.executorService = executorService;
        this.objectMapper = objectMapper;
        redisUrl = config.getString(Keys.BROADCAST_ADDRESS);
        publisherPool = new JedisPool(redisUrl);
    }

    @Override
    public boolean singleInstance() {
        return false;
    }

    @Override
    protected void sendMessage(BroadcastMessage message) {
        try (Jedis publisher = publisherPool.getResource()) {
            String payload = id + ":" + objectMapper.writeValueAsString(message);
            publisher.publish(channel, payload);
        } catch (IOException | JedisException e) {
            LOGGER.warn("Broadcast failed", e);
        }
    }

    @Override
    public synchronized void start() throws IOException {
        if (!started.compareAndSet(false, true)) {
            return;
        }
        running.set(true);
        try {
            receiverFuture = executorService.submit(this::runReceiver);
        } catch (RuntimeException e) {
            running.set(false);
            started.set(false);
            throw e;
        }
    }

    @Override
    public synchronized void stop() {
        running.set(false);

        Jedis activeSubscriber = subscriber;
        if (activeSubscriber != null) {
            try {
                activeSubscriber.close();
            } catch (JedisException e) {
                LOGGER.warn("Subscriber close failed", e);
            }
        }

        Future<?> activeReceiver = receiverFuture;
        if (activeReceiver != null) {
            activeReceiver.cancel(true);
            receiverFuture = null;
        }

        try {
            publisherPool.close();
        } catch (JedisException e) {
            LOGGER.warn("Publisher close failed", e);
        }
    }

    private void runReceiver() {
        long retryDelayMillis = INITIAL_RETRY_DELAY_MILLIS;
        while (running.get() && !Thread.currentThread().isInterrupted()) {
            long connectedAtNanos = 0;
            try (Jedis connection = new Jedis(redisUrl)) {
                subscriber = connection;
                connection.connect();
                if (!running.get()) {
                    break;
                }
                LOGGER.info("Redis broadcast subscriber connected");
                connectedAtNanos = System.nanoTime();
                connection.subscribe(new JedisPubSub() {
                    @Override
                    public void onMessage(String messageChannel, String message) {
                        try {
                            String[] parts = message.split(":", 2);
                            if (channel.equals(messageChannel) && parts.length == 2 && !id.equals(parts[0])) {
                                handleMessage(objectMapper.readValue(parts[1], BroadcastMessage.class));
                            }
                        } catch (Exception e) {
                            LOGGER.warn("Broadcast handleMessage failed", e);
                        }
                    }
                }, channel);
                if (running.get()) {
                    LOGGER.warn("Redis broadcast subscription ended unexpectedly");
                }
            } catch (JedisException e) {
                if (running.get()) {
                    LOGGER.warn("Redis broadcast subscriber disconnected", e);
                }
            } finally {
                subscriber = null;
            }

            boolean stableConnection = connectedAtNanos > 0
                    && System.nanoTime() - connectedAtNanos >= TimeUnit.MINUTES.toNanos(1);
            if (stableConnection) {
                retryDelayMillis = INITIAL_RETRY_DELAY_MILLIS;
            }

            if (running.get() && !Thread.currentThread().isInterrupted()) {
                long delay = Math.min(MAX_RETRY_DELAY_MILLIS, withJitter(retryDelayMillis));
                try {
                    TimeUnit.MILLISECONDS.sleep(delay);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                if (!stableConnection) {
                    retryDelayMillis = Math.min(retryDelayMillis * 2, MAX_RETRY_DELAY_MILLIS);
                }
            }
        }
    }

    private long withJitter(long delayMillis) {
        double multiplier = ThreadLocalRandom.current().nextDouble(0.8, 1.2);
        return Math.max(1, (long) (delayMillis * multiplier));
    }

}
