package bg.bulnao.trbg.kernel;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;

/**
 * Квалифициран електронен времеви печат по чл. 12, ал. 5 НОИИСРЕАУ и
 * Регламент (ЕС) № 910/2014 (eIDAS), издаден от доверителна услуга.
 *
 * <p>{@link #tokenRfc3161} съдържа суровия токен от доставчика (RFC 3161), когато е наличен —
 * за dev/тестова среда доставчикът е мок (виж {@code TimestampAuthorityPort} в trbg-m12-journal)
 * и полето остава null.
 *
 * <p>{@code equals}/{@code hashCode} са ръчно предефинирани (не автогенерираните за record) —
 * генерираните биха сравнявали {@code byte[]} по референтна, не съдържателна равност (виж код
 * ревюто от 2026-09-05). В момента "спящо" (полето винаги null от мок доставчика), но ще стане
 * реален проблем щом бъде включен истински TSA адаптер.
 */
public record QualifiedTimestamp(Instant timestamp, String issuer, byte[] tokenRfc3161) {

    public QualifiedTimestamp {
        Objects.requireNonNull(timestamp, "timestamp");
        Objects.requireNonNull(issuer, "issuer");
    }

    public static QualifiedTimestamp mock(Instant timestamp) {
        return new QualifiedTimestamp(timestamp, "trbg-dev-mock-tsa", null);
    }

    /** Без времеви печат — само часът на сървъра. */
    public static QualifiedTimestamp none(Instant timestamp) {
        return new QualifiedTimestamp(timestamp, "none", null);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof QualifiedTimestamp other)) {
            return false;
        }
        return timestamp.equals(other.timestamp) && issuer.equals(other.issuer)
                && Arrays.equals(tokenRfc3161, other.tokenRfc3161);
    }

    @Override
    public int hashCode() {
        return Objects.hash(timestamp, issuer, Arrays.hashCode(tokenRfc3161));
    }
}
