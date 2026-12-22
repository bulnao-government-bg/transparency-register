package bg.bulnao.trbg.m01.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class IdentityKeyTest {

    @Test
    void natural_person_particulars_key_carries_identifier_type() {
        Person person = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        var particulars = new NaturalPersonParticulars(person, "ivan@example.bg", "+359888000000", Optional.empty());

        assertThat(IdentityKey.of(particulars)).isEqualTo(new IdentityKey("EGN", "1234567890"));
    }

    @Test
    void legal_entity_particulars_key_uses_empty_identifier_type_not_null() {
        var identity = new EntityIdentity("BG", "Агенция по вписванията", "177208082", "ACME ЕООД");
        var representative = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        var particulars = new LegalEntityParticulars(identity, List.of(representative), "acme@example.bg", "+359888000000", 1);

        assertThat(IdentityKey.of(particulars)).isEqualTo(new IdentityKey("", "177208082"));
    }

    @Test
    void natural_person_principal_key_carries_identifier_type() {
        Person person = new Person("EGN", "9876543210", "Петър", Optional.empty(), "Петров");

        assertThat(IdentityKey.of(new NaturalPersonPrincipal(person))).isEqualTo(new IdentityKey("EGN", "9876543210"));
    }

    @Test
    void legal_entity_principal_key_uses_empty_identifier_type_not_null() {
        var identity = new EntityIdentity("BG", "Агенция по вписванията", "831641791", "Министерство Х");

        assertThat(IdentityKey.of(new LegalEntityPrincipal(identity))).isEqualTo(new IdentityKey("", "831641791"));
    }
}
