package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.CommercialRegisterEntry;
import bg.bulnao.trbg.m09.domain.RegistrySource;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.domain.RepresentationMode;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * БУЛСТАТ {@code GetStateOfPlay}: състояние ({@code State/State/Code}), начин на представляване
 * ({@code RepresentationType}), правна форма. Фикстурите са съкратени копия на реални отговори от
 * RegiX (ЕИК 176268660 — ДЗЗД със състояние 575 и един управител; ЕИК 000707577 — сдружение с
 * {@code RepresentationType=3} и два управителя плюс колективен орган).
 */
class RegixBulstatStateTest {

    private static String person(String egn, String name) {
        return "<RelatedSubject xmlns=\"http://www.bulstat.bg/SubjectRelManager\"><NaturalPersonSubject xmlns=\"http://www.bulstat.bg/Subject\">"
                + "<EGN xmlns=\"http://www.bulstat.bg/NaturalPerson\">" + egn + "</EGN>"
                + "<CyrillicName xmlns=\"http://www.bulstat.bg/NaturalPerson\">" + name + "</CyrillicName>"
                + "</NaturalPersonSubject></RelatedSubject>";
    }

    private static String manager(String egn, String name, int position) {
        return "<Managers>" + person(egn, name) + "<Position xmlns=\"http://www.bulstat.bg/SubjectRelManager\"><Code>" + position
                + "</Code></Position></Managers>";
    }

    private static String state(String entryTime, String code) {
        return "<State><EntryTime xmlns=\"http://www.bulstat.bg/Entry\">" + entryTime + "</EntryTime>"
                + "<State xmlns=\"http://www.bulstat.bg/SubjectPropState\"><Code xmlns=\"http://www.bulstat.bg/NomenclatureEntry\">"
                + code + "</Code></State></State>";
    }

    private static String representation(String entryTime, String code, String description) {
        return "<RepresentationType><EntryTime xmlns=\"http://www.bulstat.bg/Entry\">" + entryTime + "</EntryTime>"
                + "<Type xmlns=\"http://www.bulstat.bg/SubjectPropRepresentationType\"><Code xmlns=\"http://www.bulstat.bg/NomenclatureEntry\">"
                + code + "</Code></Type>"
                + (description == null ? "" : "<Description xmlns=\"http://www.bulstat.bg/SubjectPropRepresentationType\">" + description + "</Description>")
                + "</RepresentationType>";
    }

    private static String subject(String legalFormCode) {
        return "<Subject><LegalEntitySubject xmlns=\"http://www.bulstat.bg/Subject\">"
                + "<LegalForm xmlns=\"http://www.bulstat.bg/LegalEntity\"><Code xmlns=\"http://www.bulstat.bg/NomenclatureEntry\">"
                + legalFormCode + "</Code></LegalForm>"
                + "<CyrillicFullName xmlns=\"http://www.bulstat.bg/LegalEntity\">ФИРМА</CyrillicFullName></LegalEntitySubject></Subject>";
    }

    private static CommercialRegisterEntry map(String legalFormCode, String... blocks) {
        String xml = "<StateOfPlay xmlns=\"http://www.bulstat.bg/StateOfPlay\">" + subject(legalFormCode) + String.join("", blocks)
                + "</StateOfPlay>";
        Element root = RegixXml.parse(xml.getBytes(StandardCharsets.UTF_8)).getDocumentElement();
        return RegixCommercialRegisterAdapter.mapBulstat("1", root).orElseThrow();
    }

    @Test
    void real_dzzd_in_state_575_is_terminated_with_legal_form_and_a_single_manager() {
        CommercialRegisterEntry e = map("472", state("2017-01-30T10:16:25.214", "575"),
                manager("7504094565", "ИВАЙЛО БОРИСОВ ФИЛИПОВ", 635),
                // съдружниците са отделен блок и не са управители
                "<Partners><RelatedSubject xmlns=\"http://www.bulstat.bg/SubjectRelPartner\"><LegalEntitySubject xmlns=\"http://www.bulstat.bg/Subject\">"
                        + "<LegalForm xmlns=\"http://www.bulstat.bg/LegalEntity\"><Code>458</Code></LegalForm></LegalEntitySubject></RelatedSubject></Partners>");

        assertThat(e.source()).isEqualTo(RegistrySource.BULSTAT);
        assertThat(e.status()).isEqualTo(RegistrySubjectStatus.TERMINATED);
        assertThat(e.legalFormAbbr()).isEqualTo("ДЗЗД");
        assertThat(e.legalFormName()).isEqualTo("Дружество по ЗЗД");
        assertThat(e.managers()).hasSize(1);
        assertThat(e.signing().representationMode()).isEqualTo(RepresentationMode.UNKNOWN);
        assertThat(e.signing().representationPeople()).isEqualTo(1);
    }

    @Test
    void real_association_with_other_way_flags_review_with_the_description_and_ignores_collective_body() {
        String description = "Организацията се представлява от президента, а в негово отсъствие - от вицепрезидента.";
        CommercialRegisterEntry e = map("486", state("1999-01-01T01:00:00", "571"),
                representation("2019-04-01T16:28:26.797", "3", description),
                manager("6110036427", "ИОАНИС ПАРМЕНИОН ПАРТЕНИОТИС", 1206),
                manager("5808236840", "ДИМИТЪР РАДОСЛАВОВ МАНОЛОВ", 633),
                // колективният орган повтаря управителите и добавя още хора — не се броят
                "<CollectiveBodies><Members xmlns=\"http://www.bulstat.bg/SubjectPropCollectiveBody\">"
                        + person("6906273855", "НЕЛИ ХРИСТОВА-БОЯНОВА") + "</Members>"
                        + "<Members xmlns=\"http://www.bulstat.bg/SubjectPropCollectiveBody\">"
                        + person("5808236840", "ДИМИТЪР РАДОСЛАВОВ МАНОЛОВ") + "</Members></CollectiveBodies>");

        assertThat(e.status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
        assertThat(e.liquidationOrInsolvency()).isNull();
        assertThat(e.legalFormAbbr()).isNull();
        assertThat(e.legalFormName()).isEqualTo("Сдружение");
        assertThat(e.wayOfRepresentation()).isEqualTo("По друг начин");
        assertThat(e.managers()).extracting(m -> m.identifier()).containsExactly("6110036427", "5808236840");
        assertThat(e.signing().representationMode()).isEqualTo(RepresentationMode.OTHER);
        assertThat(e.signing().representationPeople()).isEqualTo(2);
    }

    @Test
    void state_codes_map_to_status_and_liquidation_hint() {
        String[][] cases = {
                {"571", "ACTIVE", null}, {"574", "TERMINATED", "Liquidation"}, {"572", "TERMINATED", "Insolvency"},
                {"573", "TERMINATED", "Insolvency"}, {"575", "TERMINATED", null}, {"1", "DELETED", null},
                {"2", "DELETED", null}, {"9999", "ACTIVE", null}};
        for (String[] c : cases) {
            CommercialRegisterEntry e = map("456", state("2020-01-01T00:00:00", c[0]));
            assertThat(e.status()).as("код " + c[0]).hasToString(c[1]);
            assertThat(e.liquidationOrInsolvency()).as("код " + c[0]).isEqualTo(c[2]);
        }
        assertThat(map("456").status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
    }

    @Test
    void the_latest_state_by_entry_time_wins() {
        CommercialRegisterEntry e = map("456", state("2010-01-01T00:00:00", "575"), state("2021-01-01T00:00:00", "571"));

        assertThat(e.status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
    }

    @Test
    void representation_type_codes_map_to_modes_and_latest_wins() {
        assertThat(map("456", representation("2020-01-01T00:00:00", "1", null)).signing().representationMode())
                .isEqualTo(RepresentationMode.JOINTLY);
        assertThat(map("456", representation("2020-01-01T00:00:00", "2", null)).signing().representationMode())
                .isEqualTo(RepresentationMode.SEVERALLY);
        assertThat(map("456", representation("2020-01-01T00:00:00", "7", null)).signing().representationMode())
                .isEqualTo(RepresentationMode.UNKNOWN);
        assertThat(map("456", representation("2015-01-01T00:00:00", "1", null), representation("2022-01-01T00:00:00", "2", null))
                .signing().representationMode()).isEqualTo(RepresentationMode.SEVERALLY);
    }

    @Test
    void duplicate_manager_is_counted_once_and_unknown_legal_form_is_null() {
        CommercialRegisterEntry e = map("77777", manager("5808236840", "ДИМИТЪР", 633), manager("5808236840", "ДИМИТЪР", 1206));

        assertThat(e.signing().representationPeople()).isEqualTo(1);
        assertThat(e.legalFormAbbr()).isNull();
        assertThat(e.legalFormName()).isNull();
    }
}
