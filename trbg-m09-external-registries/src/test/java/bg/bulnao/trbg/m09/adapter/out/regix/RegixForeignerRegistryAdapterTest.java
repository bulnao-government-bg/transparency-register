package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.ForeignerRegistryRecord;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class RegixForeignerRegistryAdapterTest {

    private static final String NS = "http://egov.bg/RegiX/MVR/RCH//ForeignIdentityInfoResponse";

    private static Element response(String body) {
        return RegixXml.parse(("<ForeignIdentityInfoResponse xmlns=\"" + NS + "\">" + body + "</ForeignIdentityInfoResponse>")
                .getBytes(StandardCharsets.UTF_8)).getDocumentElement();
    }

    private static final String NAMES =
            "<PersonNames><FirstName>Джон</FirstName><Surname>Х</Surname><FamilyName>Доу</FamilyName></PersonNames>";

    @Test
    void return_code_0100_yields_empty() {
        assertThat(RegixForeignerRegistryAdapter.map("1000000000",
                response("<ReturnInformations><ReturnCode>0100</ReturnCode></ReturnInformations>"))).isEmpty();
    }

    @Test
    void maps_living_foreigner_with_names_and_nationality() {
        Optional<ForeignerRegistryRecord> r = RegixForeignerRegistryAdapter.map("1000000000", response(
                "<ReturnInformations><ReturnCode>0000</ReturnCode></ReturnInformations>" + NAMES
                        + "<BirthDate>1980-01-01</BirthDate>"
                        + "<NationalityList><Nationality><NationalityCode>DEU</NationalityCode></Nationality></NationalityList>"));

        assertThat(r).isPresent();
        assertThat(r.get().status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
        assertThat(r.get().name().fullName()).isEqualTo("Джон Х Доу");
        assertThat(r.get().nationalityCode()).isEqualTo("DEU");
    }

    @Test
    void treats_sentinel_death_date_as_alive() {
        Optional<ForeignerRegistryRecord> r = RegixForeignerRegistryAdapter.map("1000000000",
                response(NAMES + "<BirthDate>1980-01-01</BirthDate><DeathDate>1900-01-01</DeathDate>"));

        assertThat(r.orElseThrow().status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
    }

    @Test
    void missing_names_yields_empty() {
        assertThat(RegixForeignerRegistryAdapter.map("1000000000",
                response("<ReturnInformations><ReturnCode>0000</ReturnCode></ReturnInformations><BirthDate>1980-01-01</BirthDate>")))
                .isEmpty();
    }
}
