package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.CommercialRegisterEntry;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Регресия срещу истински {@code GetStateOfPlay} отговор (RegiX TEST среда,
 * УИК 1212120908 = "АМПЕРЕЛ ООД", уловен през {@code regix_call_log.raw_response}
 * при диагностика на "защо не се зареждат законни представители" — виж чата).
 * Проверява целия път {@link RegixSoap#parse} + {@link RegixCommercialRegisterAdapter#mapBulstat}
 * с реалната, дълбоко-вложена структура (за разлика от опростените ръчни фикстури в
 * {@link RegixCommercialRegisterAdapterTest}).
 */
class RegixBulstatRealResponseTest {

    private static final String RAW_ENVELOPE = """
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
            \t<s:Body xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xmlns:xsd="http://www.w3.org/2001/XMLSchema">
            \t\t<ExecuteResponse xmlns="http://egov.bg/RegiX">
            \t\t\t<ExecuteResult>
            \t\t\t\t<ServiceResultData xmlns="http://egov.bg/RegiX/SignedData">
            \t\t\t\t\t<IsReady>true</IsReady>
            \t\t\t\t\t<Data id="data">
            \t\t\t\t\t\t<Request id="request">
            \t\t\t\t\t\t\t<GetStateOfPlayRequest xmlns="http://www.bulstat.bg/GetStateOfPlayRequest">
            \t\t\t\t\t\t\t\t<UIC>1212120908</UIC>
            \t\t\t\t\t\t\t</GetStateOfPlayRequest>
            \t\t\t\t\t\t</Request>
            \t\t\t\t\t\t<Response id="response">
            \t\t\t\t\t\t\t<StateOfPlay xmlns="http://www.bulstat.bg/StateOfPlay">
            \t\t\t\t\t\t\t\t<Subject>
            \t\t\t\t\t\t\t\t\t<EntryTime xmlns="http://www.bulstat.bg/Entry">2001-12-17T09:30:47Z</EntryTime>
            \t\t\t\t\t\t\t\t\t<UIC xmlns="http://www.bulstat.bg/Subject">
            \t\t\t\t\t\t\t\t\t\t<EntryTime xmlns="http://www.bulstat.bg/Entry">2001-12-17T09:30:47Z</EntryTime>
            \t\t\t\t\t\t\t\t\t\t<UIC xmlns="http://www.bulstat.bg/UIC">1212120908</UIC>
            \t\t\t\t\t\t\t\t\t\t<UICType xmlns="http://www.bulstat.bg/UIC">
            \t\t\t\t\t\t\t\t\t\t\t<Code xmlns="http://www.bulstat.bg/NomenclatureEntry">1</Code>
            \t\t\t\t\t\t\t\t\t\t</UICType>
            \t\t\t\t\t\t\t\t\t</UIC>
            \t\t\t\t\t\t\t\t\t<SubjectType xmlns="http://www.bulstat.bg/Subject">
            \t\t\t\t\t\t\t\t\t\t<Code xmlns="http://www.bulstat.bg/NomenclatureEntry">897</Code>
            \t\t\t\t\t\t\t\t\t</SubjectType>
            \t\t\t\t\t\t\t\t\t<LegalEntitySubject xmlns="http://www.bulstat.bg/Subject">
            \t\t\t\t\t\t\t\t\t\t<EntryTime xmlns="http://www.bulstat.bg/Entry">2001-12-17T09:30:47Z</EntryTime>
            \t\t\t\t\t\t\t\t\t\t<Country xmlns="http://www.bulstat.bg/LegalEntity">
            \t\t\t\t\t\t\t\t\t\t\t<Code xmlns="http://www.bulstat.bg/NomenclatureEntry">100</Code>
            \t\t\t\t\t\t\t\t\t\t</Country>
            \t\t\t\t\t\t\t\t\t\t<LegalForm xmlns="http://www.bulstat.bg/LegalEntity">
            \t\t\t\t\t\t\t\t\t\t\t<Code xmlns="http://www.bulstat.bg/NomenclatureEntry">486</Code>
            \t\t\t\t\t\t\t\t\t\t</LegalForm>
            \t\t\t\t\t\t\t\t\t\t<CyrillicFullName xmlns="http://www.bulstat.bg/LegalEntity">АМПЕРЕЛ ООД</CyrillicFullName>
            \t\t\t\t\t\t\t\t\t\t<CyrillicShortName xmlns="http://www.bulstat.bg/LegalEntity">АМПЕРЕЛ</CyrillicShortName>
            \t\t\t\t\t\t\t\t\t\t<LatinFullName xmlns="http://www.bulstat.bg/LegalEntity">Amperel Ltd</LatinFullName>
            \t\t\t\t\t\t\t\t\t</LegalEntitySubject>
            \t\t\t\t\t\t\t\t</Subject>
            \t\t\t\t\t\t\t\t<State>
            \t\t\t\t\t\t\t\t\t<EntryTime xmlns="http://www.bulstat.bg/Entry">2017-04-19T08:13:27.252</EntryTime>
            \t\t\t\t\t\t\t\t\t<State xmlns="http://www.bulstat.bg/SubjectPropState">
            \t\t\t\t\t\t\t\t\t\t<Code xmlns="http://www.bulstat.bg/NomenclatureEntry">571</Code>
            \t\t\t\t\t\t\t\t\t</State>
            \t\t\t\t\t\t\t\t</State>
            \t\t\t\t\t\t\t\t<Managers>
            \t\t\t\t\t\t\t\t\t<EntryTime xmlns="http://www.bulstat.bg/Entry">2015-02-19T13:36:08</EntryTime>
            \t\t\t\t\t\t\t\t\t<RelatedSubject xmlns="http://www.bulstat.bg/SubjectRelManager">
            \t\t\t\t\t\t\t\t\t\t<EntryTime xmlns="http://www.bulstat.bg/Entry">2001-06-18T14:21:17</EntryTime>
            \t\t\t\t\t\t\t\t\t\t<UIC xmlns="http://www.bulstat.bg/Subject">
            \t\t\t\t\t\t\t\t\t\t\t<EntryTime xmlns="http://www.bulstat.bg/Entry">2003-01-25T16:23:54</EntryTime>
            \t\t\t\t\t\t\t\t\t\t\t<UIC xmlns="http://www.bulstat.bg/UIC">1110150562011</UIC>
            \t\t\t\t\t\t\t\t\t\t\t<UICType xmlns="http://www.bulstat.bg/UIC">
            \t\t\t\t\t\t\t\t\t\t\t\t<Code xmlns="http://www.bulstat.bg/NomenclatureEntry">1</Code>
            \t\t\t\t\t\t\t\t\t\t\t</UICType>
            \t\t\t\t\t\t\t\t\t\t</UIC>
            \t\t\t\t\t\t\t\t\t\t<SubjectType xmlns="http://www.bulstat.bg/Subject">
            \t\t\t\t\t\t\t\t\t\t\t<Code xmlns="http://www.bulstat.bg/NomenclatureEntry">897</Code>
            \t\t\t\t\t\t\t\t\t\t</SubjectType>
            \t\t\t\t\t\t\t\t\t\t<NaturalPersonSubject xmlns="http://www.bulstat.bg/Subject">
            \t\t\t\t\t\t\t\t\t\t\t<EntryTime xmlns="http://www.bulstat.bg/Entry">2001-05-01T00:00:00</EntryTime>
            \t\t\t\t\t\t\t\t\t\t\t<Country xmlns="http://www.bulstat.bg/NaturalPerson">
            \t\t\t\t\t\t\t\t\t\t\t\t<Code xmlns="http://www.bulstat.bg/NomenclatureEntry">100</Code>
            \t\t\t\t\t\t\t\t\t\t\t</Country>
            \t\t\t\t\t\t\t\t\t\t\t<EGN xmlns="http://www.bulstat.bg/NaturalPerson">6908080808</EGN>
            \t\t\t\t\t\t\t\t\t\t\t<CyrillicName xmlns="http://www.bulstat.bg/NaturalPerson">МАРИЯ ГЕОРГИЕВА ГЕОРГИЕВА</CyrillicName>
            \t\t\t\t\t\t\t\t\t\t\t<LatinName xmlns="http://www.bulstat.bg/NaturalPerson">MARIYA GEORGIEVA GEORGIEVA</LatinName>
            \t\t\t\t\t\t\t\t\t\t\t<BirthDate xmlns="http://www.bulstat.bg/NaturalPerson">1969-08-08T00:00:00.000</BirthDate>
            \t\t\t\t\t\t\t\t\t\t</NaturalPersonSubject>
            \t\t\t\t\t\t\t\t\t</RelatedSubject>
            \t\t\t\t\t\t\t\t\t<Position xmlns="http://www.bulstat.bg/SubjectRelManager">
            \t\t\t\t\t\t\t\t\t\t<Code xmlns="http://www.bulstat.bg/NomenclatureEntry">640</Code>
            \t\t\t\t\t\t\t\t\t</Position>
            \t\t\t\t\t\t\t\t</Managers>
            \t\t\t\t\t\t\t</StateOfPlay>
            \t\t\t\t\t\t</Response>
            \t\t\t\t\t\t<Matrix xsi:nil="true"/>
            \t\t\t\t\t</Data>
            \t\t\t\t\t<HasError>false</HasError>
            \t\t\t\t\t<Error xsi:nil="true"/>
            \t\t\t\t\t<ServiceCallID>16025345</ServiceCallID>
            \t\t\t\t</ServiceResultData>
            \t\t\t</ExecuteResult>
            \t\t</ExecuteResponse>
            \t</s:Body>
            </s:Envelope>
            """;

    @Test
    void real_bulstat_response_maps_the_registered_manager() {
        RegixSoap.Result result = RegixSoap.parse(RAW_ENVELOPE.getBytes(StandardCharsets.UTF_8));

        assertThat(result.hasError()).isFalse();
        Element payload = result.payload().orElseThrow();

        Optional<CommercialRegisterEntry> entry = RegixCommercialRegisterAdapter.mapBulstat("1212120908", payload);

        assertThat(entry).isPresent();
        assertThat(entry.get().name()).isEqualTo("АМПЕРЕЛ ООД");
        assertThat(entry.get().managers()).hasSize(1);
        assertThat(entry.get().managers().get(0).identifier()).isEqualTo("6908080808");
        assertThat(entry.get().managers().get(0).name().fullName()).isEqualTo("МАРИЯ ГЕОРГИЕВА ГЕОРГИЕВА");
    }

    private static CommercialRegisterEntry mapWithout(String... removedPatterns) {
        String xml = RAW_ENVELOPE;
        for (String p : removedPatterns) {
            xml = xml.replaceAll(p, "");
        }
        return RegixCommercialRegisterAdapter.mapBulstat("1212120908",
                RegixSoap.parse(xml.getBytes(StandardCharsets.UTF_8)).payload().orElseThrow()).orElseThrow();
    }

    @Test
    void bulstat_person_without_egn_is_other_with_birth_date() {
        assertThat(mapWithout("(?m)^.*<EGN .*$").managers())
                .extracting(x -> x.identifier(), x -> x.identifierType())
                .containsExactly(org.assertj.core.groups.Tuple.tuple("1969-08-08", "OTHER"));
    }

    @Test
    void bulstat_person_without_egn_and_birth_date_is_other_with_empty_identifier() {
        CommercialRegisterEntry entry = mapWithout("(?m)^.*<EGN .*$", "(?m)^.*<BirthDate .*$");

        assertThat(entry.managers()).extracting(x -> x.identifier(), x -> x.identifierType())
                .containsExactly(org.assertj.core.groups.Tuple.tuple("", "OTHER"));
        assertThat(entry.signing().representationIds()).isEmpty();
    }

    @Test
    void bulstat_person_without_egn_and_name_is_skipped() {
        assertThat(mapWithout("(?m)^.*<EGN .*$", "(?m)^.*<CyrillicName .*$").managers()).isEmpty();
    }
}
