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
import java.net.ServerSocket;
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

    private static final String REDIS_SERVER = System.getenv("TRAKL_TEST_REDIS_SERVER");
    private static final long DEVICE_ID = 987654321L;

    @Test
    void recoversFromRedisStartupOutageSubscriberLossAndServerRestart() throws Exception {
        assumeTrue(REDIS_SERVER != null && !REDIS_SERVER.isBlank(),
                "Redis lifecycle integration test is not configured");

        int port;
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            port = serverSocket.getLocalPort();
        }
        String redisUrl = "redis://127.0.0.1:" + port;
        ExecutorService firstExecutor = Executors.newSingleThreadExecutor();
        ExecutorService secondExecutor = Executors.newSingleThreadExecutor();
        RedisBroadcastService first = createService(firstExecutor, redisUrl);
        RedisBroadcastService second = createService(secondExecutor, redisUrl);
        AtomicInteger received = new AtomicInteger();
        CountDownLatch initialMessage = new CountDownLatch(1);
        CountDownLatch subscriberRecoveryMessage = new CountDownLatch(1);
        CountDownLatch serverRestartMessage = new CountDownLatch(1);
        Process redis = null;

        second.registerListener(new BroadcastInterface() {
            @Override
            public void updateCommand(boolean local, long deviceId) {
                if (!local && deviceId == DEVICE_ID) {
                    int count = received.incrementAndGet();
                    if (count == 1) {
                        initialMessage.countDown();
                    } else if (count == 2) {
                        subscriberRecoveryMessage.countDown();
                    } else {
                        serverRestartMessage.countDown();
                    }
                }
            }
        });

        try {
            // Receivers must start even while Redis is unavailable.
            first.start();
            second.start();
            Thread.sleep(1_500);
            redis = startRedis(REDIS_SERVER, port);
            awaitRedisPubSubClients(redisUrl, 2, 15);

            first.updateCommand(true, DEVICE_ID);
            assertTrue(initialMessage.await(5, TimeUnit.SECONDS),
                    "The second instance should receive a broadcast after Redis becomes available");

            int killed = Integer.parseInt(redisCommand(redisUrl, "CLIENT", "KILL", "TYPE", "PUBSUB"));
            assertTrue(killed >= 2, "Redis should terminate both active subscriber connections");
            awaitRedisPubSubClients(redisUrl, 2, 15);
            publishUntilReceived(first, subscriberRecoveryMessage);

            // Stop the Redis process itself, then restart it at the same address.
            redis.destroyForcibly();
            assertTrue(redis.waitFor(5, TimeUnit.SECONDS), "Redis process should stop");
            redis = null;

            // A publish during the outage must fail locally without disabling later publishing.
            first.updateCommand(true, DEVICE_ID);
            Thread.sleep(1_500);
            redis = startRedis(REDIS_SERVER, port);
            awaitRedisPubSubClients(redisUrl, 2, 20);
            publishUntilReceived(first, serverRestartMessage);
        } finally {
            first.stop();
            second.stop();
            firstExecutor.shutdownNow();
            secondExecutor.shutdownNow();
            if (redis != null) {
                redis.destroyForcibly();
                assertTrue(redis.waitFor(5, TimeUnit.SECONDS), "Redis process should stop during cleanup");
            }
            assertTrue(firstExecutor.awaitTermination(5, TimeUnit.SECONDS),
                    "First receiver executor should terminate after stop");
            assertTrue(secondExecutor.awaitTermination(5, TimeUnit.SECONDS),
                    "Second receiver executor should terminate after stop");
        }
    }

    private static RedisBroadcastService createService(ExecutorService executor, String redisUrl) throws IOException {
        Config config = new Config();
        config.setString(Keys.BROADCAST_ADDRESS, redisUrl);
        return new RedisBroadcastService(config, executor, new ObjectMapper());
    }

    private static Process startRedis(String executable, int port) throws Exception {
        Process process = new ProcessBuilder(executable, "--bind", "127.0.0.1", "--port", Integer.toString(port),
                "--save", "", "--appendonly", "no", "--daemonize", "no", "--protected-mode", "no")
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        try {
            awaitRedisPing("redis://127.0.0.1:" + port, 10);
            return process;
        } catch (Exception e) {
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
            throw e;
        }
    }

    private static void awaitRedisPing(String redisUrl, int timeoutSeconds) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        while (System.nanoTime() < deadline) {
            try {
                if ("PONG".equals(redisCommand(redisUrl, "PING"))) {
                    return;
                }
            } catch (IOException ignored) {
                // Redis is still starting.
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Redis did not become ready");
    }

    private static void awaitRedisPubSubClients(String redisUrl, int expected, int timeoutSeconds) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        while (System.nanoTime() < deadline) {
            if (countPubSubClients(redisCommand(redisUrl, "CLIENT", "LIST")) >= expected) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Expected " + expected + " Redis broadcast subscribers to connect");
    }

    private static int countPubSubClients(String clientList) {
        int count = 0;
        for (String client : clientList.split("\n")) {
            if (client.contains("flags=P")) {
                count++;
            }
        }
        return count;
    }

    private static void publishUntilReceived(RedisBroadcastService service, CountDownLatch received) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline && received.getCount() > 0) {
            service.updateCommand(true, DEVICE_ID);
            received.await(200, TimeUnit.MILLISECONDS);
        }
        assertTrue(received.getCount() == 0, "A broadcast should arrive before the recovery deadline");
    }

    private static String redisCommand(String redisUrl, String... arguments) throws IOException {
        URI uri = URI.create(redisUrl);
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
