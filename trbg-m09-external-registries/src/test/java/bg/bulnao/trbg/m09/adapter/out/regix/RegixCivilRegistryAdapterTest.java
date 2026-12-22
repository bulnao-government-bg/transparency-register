package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.CivilRegistryRecord;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class RegixCivilRegistryAdapterTest {

    private static final String NS = "http://egov.bg/RegiX/GRAO/NBD/ValidPersonResponse";

    private static Element response(String body) {
        return RegixXml.parse(("<ValidPersonResponse xmlns=\"" + NS + "\">" + body + "</ValidPersonResponse>")
                .getBytes(StandardCharsets.UTF_8)).getDocumentElement();
    }

    @Test
    void maps_living_person_with_names() {
        Optional<CivilRegistryRecord> r = RegixCivilRegistryAdapter.map("8506258485",
                response("<FirstName>Живко</FirstName><SurName>Атанасов</SurName><FamilyName>Христов</FamilyName>"
                        + "<BirthDate>1985-06-25</BirthDate>"));

        assertThat(r).isPresent();
        assertThat(r.get().status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
        assertThat(r.get().name().fullName()).isEqualTo("Живко Атанасов Христов");
        assertThat(r.get().deathDate()).isNull();
    }

    @Test
    void maps_deceased_person_from_real_death_date() {
        Optional<CivilRegistryRecord> r = RegixCivilRegistryAdapter.map("2203035885",
                response("<FirstName>Живко</FirstName><FamilyName>Христов</FamilyName>"
                        + "<BirthDate>1922-03-03</BirthDate><DeathDate>1972-01-05</DeathDate>"));

        assertThat(r).isPresent();
        assertThat(r.get().status()).isEqualTo(RegistrySubjectStatus.DECEASED);
        assertThat(r.get().deathDate()).isNotNull();
    }

    @Test
    void treats_sentinel_death_date_as_alive() {
        Optional<CivilRegistryRecord> r = RegixCivilRegistryAdapter.map("8506258485",
                response("<FirstName>Живко</FirstName><FamilyName>Христов</FamilyName>"
                        + "<BirthDate>1985-06-25</BirthDate><DeathDate>1900-01-01</DeathDate>"));

        assertThat(r).isPresent();
        assertThat(r.get().status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
        assertThat(r.get().deathDate()).isNull();
    }

    @Test
    void treats_death_before_birth_as_alive() {
        Optional<CivilRegistryRecord> r = RegixCivilRegistryAdapter.map("8506258485",
                response("<FirstName>Живко</FirstName><FamilyName>Христов</FamilyName>"
                        + "<BirthDate>1985-06-25</BirthDate><DeathDate>1980-02-02</DeathDate>"));

        assertThat(r.orElseThrow().status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
    }

    @Test
    void empty_response_yields_empty() {
        assertThat(RegixCivilRegistryAdapter.map("8506258485", response(""))).isEmpty();
    }
}
