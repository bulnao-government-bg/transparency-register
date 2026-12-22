package bg.bulnao.trbg.m08.domain;

import java.util.Objects;

/**
 * Резултат от справка за имената на физическо лице в първичен регистър (ГРАО за ЕГН; виж
 * {@link bg.bulnao.trbg.m08.port.out.NaturalPersonLookupPort}). {@link Status#UNAVAILABLE} покрива и
 * „няма запис", и недостъпен RegiX — М09 ги не различава (деградиран режим).
 */
public record NaturalPersonLookup(Status status, String fullName) {

    public enum Status { FOUND, DECEASED, UNAVAILABLE }

    public NaturalPersonLookup {
        Objects.requireNonNull(status, "status");
        if (status == Status.FOUND && (fullName == null || fullName.isBlank())) {
            throw new IllegalArgumentException("FOUND изисква имена");
        }
    }

    public static NaturalPersonLookup found(String fullName) {
        return new NaturalPersonLookup(Status.FOUND, fullName);
    }

    public static NaturalPersonLookup deceased() {
        return new NaturalPersonLookup(Status.DECEASED, null);
    }

    public static NaturalPersonLookup unavailable() {
        return new NaturalPersonLookup(Status.UNAVAILABLE, null);
    }
}
