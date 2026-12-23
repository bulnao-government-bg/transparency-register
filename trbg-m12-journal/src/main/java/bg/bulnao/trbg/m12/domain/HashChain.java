package bg.bulnao.trbg.m12.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

/**
 * SHA-256 хеш-верига за журналните записи (криптографска защита на интегритета
 * по чл. 12, ал. 1 НОИИСРЕАУ). Всеки хеш зависи от хеша на предходния запис на
 * същия агрегат — промяна на кой да е минал запис би развалила веригата от там нататък,
 * което прави подмяната откриваема при периодична проверка на целостта.
 */
public final class HashChain {

    private HashChain() {
    }

    /**
     * Действащият хеш (от 2026-12-22): обхваща и извършителя ({@code actorSeal} = вид|роля|идентификатор) и
     * момента на събитието. По-старите записи са с {@link #computeHash(String, String, String, String, Instant)}
     * и не могат да се пренапишат.
     */
    static String computeHash(String previousHash, String aggregateId, String eventType, String actorSeal,
                              Instant occurredAt, String payloadJson, Instant timestamp) {
        return computeHash("v2|" + previousHash + '|' + actorSeal + '|' + occurredAt, aggregateId, eventType,
                payloadJson, timestamp);
    }

    /** Хешът отпреди 2026-12-22 — само за проверка на стари записи; не обхваща извършителя и occurred_at. */
    public static String computeHash(String previousHash, String aggregateId, String eventType,
                                      String payloadJson, Instant timestamp) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String base = (previousHash == null ? "GENESIS" : previousHash)
                    + '|' + aggregateId
                    + '|' + eventType
                    + '|' + payloadJson
                    + '|' + timestamp.toString();
            byte[] hashBytes = digest.digest(base.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 е гарантирано наличен във всяка стандартна JDK реализация.
            throw new IllegalStateException("SHA-256 не е наличен в средата на изпълнение", e);
        }
    }
}
