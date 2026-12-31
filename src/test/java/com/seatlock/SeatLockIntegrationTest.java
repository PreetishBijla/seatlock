package com.seatlock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "seatlock.hold-ttl=PT5S",
        "seatlock.sweeper.delay=PT1S",
        "seatlock.rate-limit.ip-limit=100000",
        "seatlock.rate-limit.user-limit=100000"
})
class SeatLockIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void concurrentUsersGetExactlyOneHold() throws Exception {
        long seatId = newSeat();
        List<ResponseEntity<JsonNode>> responses =
                inParallel(50, i -> hold("user-" + i, seatId, UUID.randomUUID().toString()));

        assertEquals(1, count(responses, 201));
        assertEquals(49, count(responses, 409));
        assertEquals(1, query("SELECT count(*) FROM bookings WHERE seat_id = ?", seatId));
    }

    @Test
    void duplicateHoldRequestsShareOneBooking() throws Exception {
        long seatId = newSeat();
        String key = UUID.randomUUID().toString();
        List<ResponseEntity<JsonNode>> responses = inParallel(20, i -> hold("same-user", seatId, key));

        assertEquals(1, count(responses, 201));
        assertEquals(19, count(responses, 200));
        assertEquals(1, responses.stream().map(r -> r.getBody().get("bookingId").asLong()).distinct().count());
    }

    @Test
    void expiredHoldIsReleasedAndCannotBePaid() throws Exception {
        long seatId = newSeat();
        long bookingId = hold("late-user", seatId, UUID.randomUUID().toString())
                .getBody().get("bookingId").asLong();

        long deadline = System.currentTimeMillis() + 20_000;
        while (!"AVAILABLE".equals(seatStatus(seatId)) && System.currentTimeMillis() < deadline) {
            Thread.sleep(200);
        }

        assertEquals("AVAILABLE", seatStatus(seatId));
        assertEquals(1, query("SELECT count(*) FROM bookings WHERE id = ? AND status = 'EXPIRED'", bookingId));
        assertEquals(409, pay(bookingId, UUID.randomUUID().toString()).getStatusCode().value());
    }

    @Test
    void repeatedPaymentWebhookConfirmsOnce() throws Exception {
        long seatId = newSeat();
        long bookingId = hold("payer", seatId, UUID.randomUUID().toString())
                .getBody().get("bookingId").asLong();
        String key = UUID.randomUUID().toString();

        List<ResponseEntity<JsonNode>> responses = inParallel(6, i -> pay(bookingId, key));

        assertEquals(6, count(responses, 200));
        assertEquals("BOOKED", seatStatus(seatId));
        assertEquals(1, query("SELECT count(*) FROM outbox_events WHERE aggregate_id = ?", bookingId));
    }

    @Test
    void databaseRejectsSecondLiveBooking() {
        long seatId = newSeat();
        String sql = "INSERT INTO bookings (user_id, seat_id, status, idempotency_key, expires_at) "
                + "VALUES ('direct', ?, 'CONFIRMED', ?, now())";
        jdbc.update(sql, seatId, UUID.randomUUID().toString());

        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(sql, seatId, UUID.randomUUID().toString()));
    }

    private long newSeat() {
        JsonNode event = http.postForObject("/events",
                Map.of("name", "Test", "totalSeats", 1, "startTime", "2099-01-01T00:00:00Z"), JsonNode.class);
        JsonNode seats = http.getForObject("/events/" + event.get("id").asLong() + "/seats", JsonNode.class);
        return seats.get(0).get("id").asLong();
    }

    private ResponseEntity<JsonNode> hold(String userId, long seatId, String key) {
        return post("/bookings/hold", Map.of("userId", userId, "seatId", seatId), key);
    }

    private ResponseEntity<JsonNode> pay(long bookingId, String key) {
        return post("/webhooks/payment", Map.of("bookingId", bookingId), key);
    }

    private ResponseEntity<JsonNode> post(String path, Object body, String key) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Idempotency-Key", key);
        return http.postForEntity(path, new HttpEntity<>(body, headers), JsonNode.class);
    }

    private <T> List<T> inParallel(int times, IntFunction<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(times);
        try {
            List<Callable<T>> calls = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                int index = i;
                calls.add(() -> task.apply(index));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : pool.invokeAll(calls)) {
                results.add(future.get());
            }
            return Collections.unmodifiableList(results);
        } finally {
            pool.shutdown();
        }
    }

    private long count(List<ResponseEntity<JsonNode>> responses, int status) {
        return responses.stream().filter(r -> r.getStatusCode().value() == status).count();
    }

    private long query(String sql, long id) {
        return jdbc.queryForObject(sql, Long.class, id);
    }

    private String seatStatus(long seatId) {
        return jdbc.queryForObject("SELECT status FROM seats WHERE id = ?", String.class, seatId);
    }
}
