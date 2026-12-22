package bg.bulnao.trbg.m01.domain;

import java.util.Objects;

/**
 * Двойка (identifierType, identifier), която идентифицира еднозначно едно лице/дружество —
 * или като самата декларираща партида ({@link Particulars}), или като възложител
 * ({@link Principal}). Единна форма за двете, защото и двете носят точно този чифт полета.
 *
 * <p>За юридическо лице {@code identifierType} е празен низ (ЕИК/БУЛСТАТ няма тип), НЕ
 * {@code null} — партидните partial unique индекси за активни партиди (виж
 * V23__m01_active_partida_uniqueness.sql) разчитат на това: Postgres третира два {@code NULL}
 * като различни в UNIQUE индекс, затова празен низ е единственият начин два ЮЛ записа реално
 * да се сблъскат в индекса.
 */
public record IdentityKey(String identifierType, String identifier) {

    public IdentityKey {
        Objects.requireNonNull(identifierType, "identifierType");
        Objects.requireNonNull(identifier, "identifier");
    }

    public static IdentityKey of(Particulars particulars) {
        if (particulars instanceof NaturalPersonParticulars np) {
            return new IdentityKey(np.person().identifierType(), np.person().identifier());
        }
        LegalEntityParticulars lp = (LegalEntityParticulars) particulars;
        return new IdentityKey("", lp.identity().identifier());
    }

    public static IdentityKey of(Principal principal) {
        if (principal instanceof NaturalPersonPrincipal np) {
            return new IdentityKey(np.person().identifierType(), np.person().identifier());
        }
        LegalEntityPrincipal lp = (LegalEntityPrincipal) principal;
        return new IdentityKey("", lp.identity().identifier());
    }
}
