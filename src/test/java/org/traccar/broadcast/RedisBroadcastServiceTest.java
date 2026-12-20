/*
 * Copyright 2026 TRAKL contributors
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
import org.junit.jupiter.api.Test;
import org.traccar.config.Config;
import org.traccar.config.Keys;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class RedisBroadcastServiceTest {

    private static final String REDIS_URL = System.getenv("TRAKL_TEST_REDIS_URL");

    @Test
    void reconnectsAfterSubscriberConnectionIsKilled() throws Exception {
        assumeTrue(REDIS_URL != null && !REDIS_URL.isBlank(), "Redis integration service is not configured");

        ExecutorService firstExecutor = Executors.newSingleThreadExecutor();
        ExecutorService secondExecutor = Executors.newSingleThreadExecutor();
        RedisBroadcastService first = createService(firstExecutor);
        RedisBroadcastService second = createService(secondExecutor);
        AtomicInteger received = new AtomicInteger();
        CountDownLatch initialMessage = new CountDownLatch(1);
        CountDownLatch recoveredMessage = new CountDownLatch(1);

        second.registerListener(new BroadcastInterface() {
            @Override
            public void updateCommand(boolean local, long deviceId) {
                if (!local && deviceId == 987654321L) {
                    if (received.incrementAndGet() == 1) {
                        initialMessage.countDown();
                    } else {
                        recoveredMessage.countDown();
                    }
                }
            }
        });

        try {
            first.start();
            second.start();

            awaitRedisPubSubClients();
            first.updateCommand(true, 987654321L);
            assertTrue(initialMessage.await(5, TimeUnit.SECONDS),
                    "The second instance should receive the initial broadcast");

            int killed = Integer.parseInt(redisCommand("CLIENT", "KILL", "TYPE", "PUBSUB"));
            assertTrue(killed >= 1, "Redis should terminate at least one active subscriber connection");

            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (System.nanoTime() < deadline && recoveredMessage.getCount() > 0) {
                first.updateCommand(true, 987654321L);
                recoveredMessage.await(200, TimeUnit.MILLISECONDS);
            }
            assertTrue(recoveredMessage.getCount() == 0,
                    "The second instance should resubscribe and receive broadcasts after its connection is killed");
        } finally {
            first.stop();
            second.stop();
            firstExecutor.shutdownNow();
            secondExecutor.shutdownNow();
            assertTrue(firstExecutor.awaitTermination(5, TimeUnit.SECONDS),
                    "First receiver executor should terminate after stop");
            assertTrue(secondExecutor.awaitTermination(5, TimeUnit.SECONDS),
                    "Second receiver executor should terminate after stop");
        }
    }

    private static RedisBroadcastService createService(ExecutorService executor) throws IOException {
        Config config = new Config();
        config.setString(Keys.BROADCAST_ADDRESS, REDIS_URL);
        return new RedisBroadcastService(config, executor, new ObjectMapper());
    }

    private static void awaitRedisPubSubClients() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (redisCommand("CLIENT", "LIST").contains("flags=P")) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Redis broadcast subscribers did not connect");
    }

    private static String redisCommand(String... arguments) throws IOException {
        URI uri = URI.create(REDIS_URL);
        try (Socket socket = new Socket(uri.getHost(), uri.getPort());
                BufferedOutputStream output = new BufferedOutputStream(socket.getOutputStream());
                BufferedInputStream input = new BufferedInputStream(socket.getInputStream())) {
            output.write(("*" + arguments.length + "\r\n").getBytes(StandardCharsets.UTF_8));
            for (String argument : arguments) {
                byte[] bytes = argument.getBytes(StandardCharsets.UTF_8);
                output.write(("$" + bytes.length + "\r\n").getBytes(StandardCharsets.UTF_8));
                output.write(bytes);
                output.write("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            output.flush();

            int prefix = input.read();
            String line = readLine(input);
            if (prefix == '$') {
                int length = Integer.parseInt(line);
                byte[] response = input.readNBytes(length);
                input.readNBytes(2);
                return new String(response, StandardCharsets.UTF_8);
            }
            if (prefix == ':' || prefix == '+' || prefix == '-') {
                return line;
            }
            throw new IOException("Unexpected Redis response");
        }
    }

    private static String readLine(BufferedInputStream input) throws IOException {
        StringBuilder result = new StringBuilder();
        int previous = -1;
        int current;
        while ((current = input.read()) != -1) {
            if (previous == '\r' && current == '\n') {
                result.setLength(result.length() - 1);
                return result.toString();
            }
            result.append((char) current);
            previous = current;
        }
        throw new IOException("Unexpected end of Redis response");
    }

}
