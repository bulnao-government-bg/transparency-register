package bg.bulnao.trbg.m01.adapter.out.persistence;

import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.m01.domain.EntityIdentity;
import bg.bulnao.trbg.m01.domain.LegalEntityParticulars;
import bg.bulnao.trbg.m01.domain.NaturalPersonParticulars;
import bg.bulnao.trbg.m01.domain.Person;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * НЕ тества самата SQL заявка — тук няма достъп до реална Postgres (виж CLAUDE.md), затова
 * {@code RegistryRecordJpaRepository#findAccessibleBy} не може да се изпълни в тази среда.
 * Вместо това пази предположението, върху което тази native @Query разчита: че
 * {@link PayloadJson} сериализира {@link NaturalPersonParticulars}/{@link LegalEntityParticulars}/
 * {@link Person} точно с полетата {@code person}/{@code representatives}/{@code identifierType}/
 * {@code identifier}, чиито литерални имена заявката хардкодва в
 * {@code jsonb_build_object(...)}. Ако този тест счупи, най-вероятно и native заявката трябва
 * да се обнови (напр. при преименуване на компонент на записа) — виж design spec §2.3/§2.4.
 */
class ParticularsJsonShapeTest {

    @Test
    void naturalPersonParticulars_serializes_person_identifierType_and_identifier_keys() {
        Person person = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        NaturalPersonParticulars particulars =
                new NaturalPersonParticulars(person, "ivan@example.bg", "+359888000000", Optional.empty());

        String json = PayloadJson.serialize(particulars);

        assertThat(json).contains("\"person\":");
        assertThat(json).contains("\"identifierType\":");
        assertThat(json).contains("\"identifier\":");
    }

    @Test
    void legalEntityParticulars_serializes_representatives_identifierType_and_identifier_keys() {
        EntityIdentity identity = new EntityIdentity("BG", "Агенция по вписванията", "123456789", "Тест ЕООД");
        Person representative = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        LegalEntityParticulars particulars =
                new LegalEntityParticulars(identity, List.of(representative), "office@example.bg",
                        "+359888000000", 1);

        String json = PayloadJson.serialize(particulars);

        assertThat(json).contains("\"representatives\":");
        assertThat(json).contains("\"identifierType\":");
        assertThat(json).contains("\"identifier\":");
    }
}
