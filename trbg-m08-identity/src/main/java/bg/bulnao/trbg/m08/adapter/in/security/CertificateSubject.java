package bg.bulnao.trbg.m08.adapter.in.security;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Извличане на ЕГН/ЛНЧ от {@code subject} на клиентски КЕП сертификат (подаден от nginx
 * като {@code X-Client-Cert-Subject}). Виж {@code docs/backoffice-cert-auth.md} § 2.3.
 *
 * <p>Българските доставчици слагат идентификатора в {@code serialNumber} (OID 2.5.4.5),
 * в един от форматите: {@code PNOBG-XXXXXXXXXX} (eIDAS), {@code EGNXXXXXXXXXX},
 * {@code EGN:XXXXXXXXXX} или голо 10-цифрено.
 */
public final class CertificateSubject {

    private static final Pattern SERIAL_NUMBER = Pattern.compile(
            "(?:serialNumber|2\\.5\\.4\\.5|OID\\.2\\.5\\.4\\.5)\\s*=\\s*#?\"?([^,\"]+)\"?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TEN_DIGITS = Pattern.compile("(\\d{10})");

    private CertificateSubject() {
    }

    /** @return 10-цифреният ЕГН/ЛНЧ, или {@link Optional#empty()} ако не може да се извлече еднозначно. */
    public static Optional<String> extractNationalId(String subjectDn) {
        if (subjectDn == null || subjectDn.isBlank()) {
            return Optional.empty();
        }
        Matcher serial = SERIAL_NUMBER.matcher(subjectDn);
        if (!serial.find()) {
            return Optional.empty(); // само от serialNumber — не сканираме целия DN (риск да хванем ЕИК/др.)
        }
        Matcher digits = TEN_DIGITS.matcher(serial.group(1).trim());
        return digits.find() ? Optional.of(digits.group(1)) : Optional.empty();
    }
}
