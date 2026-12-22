package bg.bulnao.trbg.partner;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PartnerIdempotencyTest {

    private final FakeStore store = new FakeStore();
    private final PartnerIdempotency idempotency = new PartnerIdempotency(store, new ObjectMapper());

    private record Body(String topic) {
    }

    private record Result(String meetingNumber) {
    }

    private static MockHttpServletRequest req(String method, String uri) {
        return new MockHttpServletRequest(method, uri);
    }

    private ResponseEntity<Object> apply(String key, String clientId, String uri, Body body, java.util.function.Supplier<?> action) {
        return idempotency.apply(key, clientId, req("POST", uri), body, null, action);
    }

    @Test
    void first_call_runs_action_repeat_call_replays_without_rerunning() {
        AtomicInteger runs = new AtomicInteger();
        Body body = new Body("Среща за X");

        ResponseEntity<Object> first = apply("key-1", "client-a", "/api/v1/partner/meetings", body, () -> {
            runs.incrementAndGet();
            return new Result("СР-2026-000123");
        });
        ResponseEntity<Object> second = apply("key-1", "client-a", "/api/v1/partner/meetings", body, () -> {
            runs.incrementAndGet();
            return new Result("СР-2026-999999");
        });

        assertThat(runs).hasValue(1);
        assertThat(first.getBody().toString()).contains("СР-2026-000123");
        assertThat(second.getBody().toString()).contains("СР-2026-000123");
    }

    @Test
    void same_key_with_different_body_is_a_conflict() {
        apply("key-1", "client-a", "/api/v1/partner/meetings", new Body("оригинал"), () -> new Result("x"));

        assertThatThrownBy(() ->
                apply("key-1", "client-a", "/api/v1/partner/meetings", new Body("друго"), () -> new Result("y")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void same_key_same_body_but_different_resource_is_a_conflict_not_a_replay() {
        AtomicInteger runs = new AtomicInteger();
        Body body = new Body("корекция");

        apply("key-1", "client-a", "/api/v1/partner/meetings/СР-1/amend", body, () -> {
            runs.incrementAndGet();
            return new Result("СР-1");
        });

        assertThatThrownBy(() ->
                apply("key-1", "client-a", "/api/v1/partner/meetings/СР-2/amend", body, () -> {
                    runs.incrementAndGet();
                    return new Result("СР-2");
                }))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(runs).hasValue(1);
    }

    @Test
    void same_key_different_client_is_independent() {
        AtomicInteger runs = new AtomicInteger();
        apply("key-1", "client-a", "/api/v1/partner/meetings", new Body("b"), () -> { runs.incrementAndGet(); return new Result("a"); });
        apply("key-1", "client-b", "/api/v1/partner/meetings", new Body("b"), () -> { runs.incrementAndGet(); return new Result("b"); });

        assertThat(runs).hasValue(2);
    }

    @Test
    void failed_action_releases_the_key_for_retry() {
        assertThatThrownBy(() ->
                apply("key-1", "client-a", "/api/v1/partner/meetings", new Body("b"), () -> {
                    throw new IllegalStateException("домейн грешка");
                })).isInstanceOf(IllegalStateException.class);

        AtomicInteger runs = new AtomicInteger();
        apply("key-1", "client-a", "/api/v1/partner/meetings", new Body("b"), () -> {
            runs.incrementAndGet();
            return new Result("ok");
        });
        assertThat(runs).hasValue(1);
    }

    private static final class FakeStore implements PartnerRequestStore {
        private final Map<String, PartnerRequestEntity> rows = new HashMap<>();

        private static String key(String clientId, String idempotencyKey) {
            return clientId + '\0' + idempotencyKey;
        }

        @Override
        public Optional<PartnerRequestEntity> find(String clientId, String idempotencyKey) {
            return Optional.ofNullable(rows.get(key(clientId, idempotencyKey)));
        }

        @Override
        public PartnerRequestEntity reserve(String clientId, String idempotencyKey, String requestHash,
                                            String operatorReference) {
            if (rows.containsKey(key(clientId, idempotencyKey))) {
                throw new DataIntegrityViolationException("dup");
            }
            PartnerRequestEntity e = PartnerRequestEntity.pending(clientId, idempotencyKey, requestHash,
                    operatorReference, Instant.now());
            rows.put(key(clientId, idempotencyKey), e);
            return e;
        }

        @Override
        public void complete(PartnerRequestEntity entity, int responseStatus, String responseBody) {
            entity.complete(responseStatus, responseBody);
        }

        @Override
        public void release(PartnerRequestEntity entity) {
            rows.remove(key(entity.getClientId(), entity.getIdempotencyKey()));
        }

        @Override
        public int deleteOlderThan(Instant before) {
            return 0;
        }
    }
}
