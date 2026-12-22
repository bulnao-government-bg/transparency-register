package bg.bulnao.trbg.m04.domain;

import java.util.Optional;

/**
 * Представител на интереси или друг присъствал на срещата (чл. 10, ал. 1, т. 2
 * от Наредбата). {@code registrationNumber} е попълнен само когато присъствалият
 * е вписан представител на интереси (номер по чл. 6, ал. 4) — "други присъствали"
 * остават без него.
 */
public record Attendee(String fullName, String email, Optional<String> legalEntityName,
                        Optional<String> registrationNumber) {

    public Attendee {
        legalEntityName = legalEntityName == null ? Optional.empty() : legalEntityName;
        // Подрязан и без празни — П2 (М02) и М06 сравняват номера точно.
        registrationNumber = registrationNumber == null ? Optional.empty()
                : registrationNumber.map(String::trim).filter(n -> !n.isEmpty());
    }
}
