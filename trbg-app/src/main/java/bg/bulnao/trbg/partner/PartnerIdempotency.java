package bg.bulnao.trbg.partner;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.function.Supplier;

/**
 * Дедупликация на партньорските {@code POST} заявки по {@code Idempotency-Key}.
 * Повторна заявка със същия ключ (от същия клиент, същата операция и тяло) връща
 * оригиналния отговор без да изпълнява действието повторно.
 *
 * <p>Редът в {@code partner_request} се вмъква ПРЕДИ действието — UNIQUE constraint-ът
 * (client_id, idempotency_key) е мутекс: вторият едновременен опит изчаква първия. Редът,
 * действието и отговорът са в ЕДНА транзакция: при грешка или спиране на приложението по
 * средата нищо не остава записано — нито срещата, нито зает ключ — и опитът може да се повтори.
 */
@Component
class PartnerIdempotency {

    private static final Duration RETENTION = Duration.ofHours(48);

    private final PartnerRequestStore store;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate tx;

    PartnerIdempotency(PartnerRequestStore store, ObjectMapper objectMapper,
                       PlatformTransactionManager transactionManager) {
        this.store = store;
        this.objectMapper = objectMapper;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /**
     * @param idempotencyKey   от хедъра {@code Idempotency-Key} (задължителен — 400 иначе, в контролера)
     * @param clientId         партньорският client_id (от токена)
     * @param httpRequest      за да влязат методът и пътят в отпечатъка (същ ключ на друг ресурс → 409, не replay)
     * @param requestPayload   тялото на заявката — сериализира се за отпечатъка
     * @param operatorReference незадължителна операторска референция (одит на партньора)
     * @param action           самото действие; изпълнява се само при първо срещане на ключа
     */
    ResponseEntity<Object> apply(String idempotencyKey, String clientId, HttpServletRequest httpRequest,
                                  Object requestPayload, String operatorReference, Supplier<?> action) {
        String operation = httpRequest.getMethod() + ' ' + httpRequest.getRequestURI();
        String hash = sha256(clientId + '\n' + operation + '\n' + serialize(requestPayload));

        var existing = store.find(clientId, idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), hash);
        }

        try {
            return tx.execute(status -> {
                PartnerRequestEntity reserved;
                try {
                    reserved = store.reserve(clientId, idempotencyKey, hash, operatorReference);
                } catch (DataIntegrityViolationException e) {
                    throw new KeyTakenException(e);
                }
                Object result = action.get();
                store.complete(reserved, HttpStatus.OK.value(), serialize(result));
                return ResponseEntity.ok(result);
            });
        } catch (KeyTakenException raced) {
            return replay(store.find(clientId, idempotencyKey).orElseThrow(() -> raced), hash);
        }
    }

    /** Паралелен опит със същия ключ е записан пръв — различима от нарушение вътре в самото действие. */
    private static final class KeyTakenException extends RuntimeException {
        KeyTakenException(Throwable cause) {
            super("Зает Idempotency-Key", cause);
        }
    }

    private ResponseEntity<Object> replay(PartnerRequestEntity stored, String hash) {
        if (!stored.getRequestHash().equals(hash)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Idempotency-Key вече е използван с различна заявка (друга операция или тяло).");
        }
        if (stored.isPending()) { // само редове от версия, която резервираше ключа в отделна транзакция
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Заявка със същия Idempotency-Key се обработва в момента. Опитайте отново след малко.");
        }
        try {
            JsonNode body = objectMapper.readTree(stored.getResponseBody());
            return ResponseEntity.status(stored.getResponseStatus()).contentType(MediaType.APPLICATION_JSON).body(body);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Повреден кеширан отговор.");
        }
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Неуспешна сериализация.");
        }
    }

    private static String sha256(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Изчиства записи над 48ч — ключът може да се преизползва след това. */
    @Scheduled(cron = "0 30 3 * * *")
    void purgeExpired() {
        store.deleteOlderThan(Instant.now().minus(RETENTION));
    }
}
