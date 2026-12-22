package bg.bulnao.trbg.m09.domain;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Резултат от справка за физическо лице в ЕСГРАОН (ГД ГРАО) — имена + гражданско
 * състояние. {@code deathDate != null} ⇒ {@code status == DECEASED}.
 */
public record CivilRegistryRecord(String nationalId, PersonName name, LocalDate birthDate,
                                   LocalDate deathDate, RegistrySubjectStatus status, Instant asOf) {

    public CivilRegistryRecord {
        if (name == null) {
            name = PersonName.empty();
        }
    }
}
