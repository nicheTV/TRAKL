package org.traccar.trakl.domain;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class PlatformTrackingTimescaleIntegrationTest {

    private PGSimpleDataSource rootDataSource;
    private PGSimpleDataSource dataSource;
    private String schema;

    @BeforeEach
    public void setUp() throws Exception {
        String url = System.getenv("TRAKL_TEST_TIMESCALE_URL");
        assumeTrue(url != null && !url.isBlank(), "TimescaleDB integration database is not configured");

        String user = System.getenv("TRAKL_TEST_TIMESCALE_USER");
        String password = System.getenv("TRAKL_TEST_TIMESCALE_PASSWORD");
        assumeTrue(user != null && password != null, "TimescaleDB integration credentials are not configured");

        schema = "trakl_timescale_tracking_" + UUID.randomUUID().toString().replace("-", "");
        rootDataSource = new PGSimpleDataSource();
        rootDataSource.setURL(url);
        rootDataSource.setUser(user);
        rootDataSource.setPassword(password);

        try (Connection connection = rootDataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE EXTENSION IF NOT EXISTS timescaledb");
            statement.execute("CREATE SCHEMA " + schema);
        }

        dataSource = new PGSimpleDataSource();
        dataSource.setURL(url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema + ",public,_timescaledb_functions");
        dataSource.setUser(user);
        dataSource.setPassword(password);

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE tc_positions (
                        id BIGINT NOT NULL,
                        deviceid INT NOT NULL,
                        fixtime TIMESTAMP NOT NULL,
                        valid BOOLEAN NOT NULL,
                        latitude DOUBLE PRECISION NOT NULL,
                        longitude DOUBLE PRECISION NOT NULL,
                        speed DOUBLE PRECISION NOT NULL,
                        course DOUBLE PRECISION NOT NULL,
                        accuracy DOUBLE PRECISION NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE INDEX position_deviceid_fixtime
                    ON tc_positions (deviceid, fixtime)
                    """);
            statement.execute("DROP INDEX position_deviceid_fixtime");
            statement.execute("""
                    SELECT create_hypertable(
                        'tc_positions',
                        'fixtime',
                        partitioning_column => 'deviceid',
                        number_partitions => 8,
                        migrate_data => TRUE
                    )
                    """);
            statement.execute("CREATE INDEX IF NOT EXISTS tc_positions_id_idx ON tc_positions(id)");
            statement.execute("""
                    CREATE TABLE trakl_customers (
                        id BIGINT PRIMARY KEY,
                        status VARCHAR(24) NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE trakl_customer_resources (
                        id BIGINT PRIMARY KEY,
                        customer_id BIGINT NOT NULL,
                        resource_type VARCHAR(16) NOT NULL,
                        device_id INT NOT NULL,
                        status VARCHAR(16) NOT NULL
                    )
                    """);
            statement.execute("""
                    INSERT INTO trakl_customers VALUES (10, 'ACTIVE')
                    """);
            statement.execute("""
                    INSERT INTO trakl_customer_resources
                        (id, customer_id, resource_type, device_id, status)
                    VALUES (500, 10, 'DEVICE', 42, 'ACTIVE')
                    """);
            statement.execute("""
                    INSERT INTO tc_positions
                        (id, deviceid, fixtime, valid, latitude, longitude, speed, course, accuracy)
                    SELECT value, (value % 200) + 1,
                           TIMESTAMP '2026-01-01 00:00:00' + value * INTERVAL '1 second',
                           TRUE, 17.9, -76.8, 12, 90, 4
                    FROM generate_series(4, 200003) AS value
                    """);
            statement.execute("ANALYZE tc_positions");
        }
    }

    @AfterEach
    public void tearDown() throws Exception {
        if (rootDataSource != null && schema != null) {
            try (Connection connection = rootDataSource.getConnection();
                    Statement statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            }
        }
    }

    @Test
    public void migrationCreatesDeviceTimeIndexAndPlannerUsesIt() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                var indexes = statement.executeQuery("""
                        SELECT indexname, indexdef
                        FROM pg_indexes
                        WHERE schemaname = current_schema()
                          AND tablename = 'tc_positions'
                          AND indexdef ILIKE '%deviceid%'
                          AND indexdef ILIKE '%fixtime%'
                        """)) {
            assertTrue(indexes.next(),
                    "TimescaleDB migration path should create a default device/time index on the hypertable");
        }

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                var resultSet = statement.executeQuery("""
                        EXPLAIN (ANALYZE, BUFFERS, FORMAT TEXT)
                        SELECT p.id, p.fixtime, p.valid, p.latitude, p.longitude,
                               p.speed, p.course, p.accuracy
                        FROM tc_positions p
                        INNER JOIN trakl_customer_resources r
                            ON r.device_id = p.deviceid
                           AND r.customer_id = 10
                           AND r.resource_type = 'DEVICE'
                           AND r.status = 'ACTIVE'
                        INNER JOIN trakl_customers c
                            ON c.id = r.customer_id
                           AND c.status = 'ACTIVE'
                        WHERE p.deviceid = 42
                          AND p.fixtime >= TIMESTAMP '2026-01-02 00:00:00'
                          AND p.fixtime < TIMESTAMP '2026-01-03 00:00:00'
                        ORDER BY p.fixtime DESC, p.id DESC
                        LIMIT 200 OFFSET 0
                        """)) {
            StringBuilder plan = new StringBuilder();
            while (resultSet.next()) {
                plan.append(resultSet.getString(1)).append('\n');
            }
            assertTrue(plan.toString().contains("Index Scan")
                            && plan.toString().toLowerCase().contains("deviceid_fixtime"),
                    "Selective tracking query should use the TimescaleDB device/time index. Plan: " + plan);
        }
    }
}
