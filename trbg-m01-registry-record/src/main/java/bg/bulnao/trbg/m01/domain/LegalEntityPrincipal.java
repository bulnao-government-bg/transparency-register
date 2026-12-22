package bg.bulnao.trbg.m01.domain;

import java.util.Objects;

/** Възложител — юридическо лице ("declPayFree.legalPerson" per CDR03, spec лист "form"). */
public record LegalEntityPrincipal(EntityIdentity identity) implements Principal {

    public LegalEntityPrincipal {
        Objects.requireNonNull(identity, "identity");
    }
}
