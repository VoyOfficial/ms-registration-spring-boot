package br.voy.infrastructure.repository.relational;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class DestinationQuotaConcurrencyTest {

    @Test
    @DisplayName("Exactly one of two racers consumes the last call of the day")
    void onlyOneRacerConsumesTheLastCall() throws Exception {
        NearbyV2PostgresSupport.recreateAndMigrate();
        DriverManagerDataSource dataSource =
                new DriverManagerDataSource(
                        NearbyV2PostgresSupport.jdbcUrl(),
                        NearbyV2PostgresSupport.username(),
                        NearbyV2PostgresSupport.password());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Long destinationId =
                jdbc.queryForObject(
                        "SELECT id FROM registration.destination WHERE slug = 'gramado-canela'",
                        Long.class);
        assertEquals(
                150,
                jdbc.queryForObject(
                        "SELECT daily_google_calls FROM registration.destination_quota WHERE destination_id = ?",
                        Integer.class,
                        destinationId));
        assertEquals(
                0,
                jdbc.queryForObject(
                                "SELECT peak_multiplier FROM registration.destination_quota WHERE destination_id = ?",
                                java.math.BigDecimal.class,
                                destinationId)
                        .compareTo(new java.math.BigDecimal("2.5")));
        int dailyLimit =
                jdbc.queryForObject(
                        "SELECT daily_google_calls FROM registration.destination_quota WHERE destination_id = ?",
                        Integer.class,
                        destinationId);
        jdbc.update(
                "DELETE FROM registration.google_call_usage WHERE destination_id = ?",
                destinationId);
        jdbc.update(
                "INSERT INTO registration.google_call_usage (destination_id, usage_date, calls) VALUES (?, ?, ?)",
                destinationId,
                LocalDate.of(2026, 12, 13),
                dailyLimit - 1);
        JdbcDestinationQuotaAdapter adapter = new JdbcDestinationQuotaAdapter(jdbc);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger();
        try {
            Future<?> first =
                    pool.submit(() -> run(adapter, destinationId, dailyLimit, start, wins));
            Future<?> second =
                    pool.submit(() -> run(adapter, destinationId, dailyLimit, start, wins));
            start.countDown();
            first.get();
            second.get();
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, wins.get());
        assertEquals(
                dailyLimit,
                jdbc.queryForObject(
                        "SELECT calls FROM registration.google_call_usage WHERE destination_id = ?",
                        Integer.class,
                        destinationId));
    }

    private static void run(
            JdbcDestinationQuotaAdapter adapter,
            long destinationId,
            int dailyLimit,
            CountDownLatch start,
            AtomicInteger wins) {
        try {
            consume(adapter, destinationId, dailyLimit, start, wins);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private static void consume(
            JdbcDestinationQuotaAdapter adapter,
            long destinationId,
            int dailyLimit,
            CountDownLatch start,
            AtomicInteger wins)
            throws InterruptedException {
        start.await();
        if (adapter.tryConsume(destinationId, LocalDate.of(2026, 12, 13), dailyLimit)) {
            wins.incrementAndGet();
        }
    }
}
