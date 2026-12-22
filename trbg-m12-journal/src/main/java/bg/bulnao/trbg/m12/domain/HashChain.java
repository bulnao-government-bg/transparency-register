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
