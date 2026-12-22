package bg.bulnao.trbg.m09.domain;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Резултат от справка за физическо лице – чужденец в Единния регистър на
 * чужденците (МВР, Дирекция „Миграция"). {@code deathDate != null} ⇒
 * {@code status == DECEASED}.
 */
public record ForeignerRegistryRecord(String foreignerId, PersonName name, LocalDate birthDate,
                                       LocalDate deathDate, String nationalityCode,
                                       RegistrySubjectStatus status, Instant asOf) {

    public ForeignerRegistryRecord {
        if (name == null) {
            name = PersonName.empty();
        }
    }
}
