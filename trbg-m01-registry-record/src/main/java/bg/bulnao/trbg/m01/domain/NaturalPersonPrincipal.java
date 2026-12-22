package bg.bulnao.trbg.m01.domain;

import java.util.Objects;

/** Възложител — физическо лице ("declPayFree.naturalPerson" per CDR03, spec лист "form"). */
public record NaturalPersonPrincipal(Person person) implements Principal {

    public NaturalPersonPrincipal {
        Objects.requireNonNull(person, "person");
    }
}
