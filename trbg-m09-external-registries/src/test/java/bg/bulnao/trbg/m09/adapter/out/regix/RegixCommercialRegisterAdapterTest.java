package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.CommercialRegisterEntry;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.domain.RegistrySource;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.domain.RegixUnavailableException;
import bg.bulnao.trbg.m09.domain.RepresentationMode;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RegixCommercialRegisterAdapterTest {

    // --- срив на ТР: БУЛСТАТ не може да отговори вместо него -----------------------------------

    /** ТР е недостъпен; БУЛСТАТ връща {@code bulstat}. */
    private static Optional<CommercialRegisterEntry> lookupWithTradeRegisterDown(Optional<Element> bulstat) {
        RegixClient client = mock(RegixClient.class);
        when(client.execute(eq(RegixCommercialRegisterAdapter.TR_OPERATION), any(), any(), any()))
                .thenThrow(new RegixUnavailableException("ТР timeout"));
        when(client.execute(eq(RegixCommercialRegisterAdapter.BULSTAT_OPERATION), any(), any(), any()))
                .thenReturn(bulstat);
        return new RegixCommercialRegisterAdapter(client, mock(RegixProperties.class), false, false)
                .lookup("201593301", LookupContext.reconciliation(null));
    }

    private static Element bulstatInState(String code) {
        return el("<StateOfPlay><Subject><CyrillicFullName>ФИРМА</CyrillicFullName></Subject>"
                + "<State><State><Code>" + code + "</Code></State></State></StateOfPlay>");
    }

    @Test
    void trade_register_outage_is_not_reported_as_not_found_when_bulstat_is_empty() {
        assertThatThrownBy(() -> lookupWithTradeRegisterDown(Optional.empty()))
                .isInstanceOf(RegixUnavailableException.class).hasMessage("ТР timeout");
        assertThatThrownBy(() -> lookupWithTradeRegisterDown(Optional.of(el("<StateOfPlay/>"))))
                .isInstanceOf(RegixUnavailableException.class).hasMessage("ТР timeout");
    }

    @Test
    void trade_register_outage_is_not_reported_as_deleted_for_a_company_moved_to_the_trade_register() {
        assertThatThrownBy(() -> lookupWithTradeRegisterDown(Optional.of(bulstatInState("1"))))
                .isInstanceOf(RegixUnavailableException.class).hasMessage("ТР timeout");
    }

    @Test
    void bulstat_still_answers_for_its_own_subjects_during_a_trade_register_outage() {
        assertThat(lookupWithTradeRegisterDown(Optional.of(bulstatInState("571"))).orElseThrow().status())
                .isEqualTo(RegistrySubjectStatus.ACTIVE);
        assertThat(lookupWithTradeRegisterDown(Optional.of(bulstatInState("575"))).orElseThrow().status())
                .isEqualTo(RegistrySubjectStatus.TERMINATED);
    }

    private static Element el(String xml) {
        return RegixXml.parse(xml.getBytes(StandardCharsets.UTF_8)).getDocumentElement();
    }

    // --- ТР (GetActualStateV3) -----------------------------------------------------------------

    private static final String COMMON = "xmlns=\"http://egov.bg/RegiX/AV/TR/SubdeedsCommon\"";

    /** Deed с една основна подпартида (SubUICType=1), в която са {@code records}. */
    private static Element tr(String deedStatus, String deedExtra, String records) {
        return el("<ActualStateResponseV3 xmlns=\"http://egov.bg/RegiX/AV/TR/ActualStateResponseV3\"><Deed>"
                + "<DeedStatus " + COMMON + ">" + deedStatus + "</DeedStatus>"
                + "<CompanyName " + COMMON + ">ДСК ЛИЗИНГ АД</CompanyName><UIC " + COMMON + ">201593301</UIC>"
                + "<LegalForm " + COMMON + ">АД</LegalForm>" + deedExtra
                + "<Subdeeds " + COMMON + "><Subdeed SubdeedStatus=\"A\" SubUICType=\"1\"><Records>" + records
                + "</Records></Subdeed></Subdeeds></Deed></ActualStateResponseV3>");
    }

    private static String record(String field, String name, String data) {
        return "<Record><RecordData>" + data + "</RecordData><RecordId>1</RecordId><FieldIdent>" + field
                + "0</FieldIdent><MainField><MainFieldIdent>" + field + "</MainFieldIdent><MainFieldName>" + name
                + "</MainFieldName></MainField></Record>";
    }

    private static String subject(String indent, String name, String type) {
        return "<Subject IsForeignTraderText=\"0\"><Indent>" + indent + "</Indent><Name>" + name + "</Name><IndentType>"
                + type + "</IndentType><CountryID>1</CountryID><CountryName>БЪЛГАРИЯ</CountryName></Subject>";
    }

    private static String representative(String indent, String name, String type) {
        return record("00100", "Представители", "<Representative>" + subject(indent, name, type)
                + "<Person><Indent /><Name /><IndentType>Undefined</IndentType></Person></Representative>");
    }

    @Test
    void maps_active_company_with_representatives_and_managers_only() {
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("201593301", tr("N", "",
                representative("7408177123", "Йонко Петков Терзиев", "EGN")
                        + record("00070", "Управители", "<Manager>" + subject("1111111110", "Марио Манджуков", "EGN") + "</Manager>")
                        // съвет/надзорен орган не са в обхвата
                        + record("00132", "Управителен съвет", "<BoardManager2>" + subject("2222222220", "Член Съвет", "EGN") + "</BoardManager2>")));

        assertThat(r).isPresent();
        assertThat(r.get().status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
        assertThat(r.get().source()).isEqualTo(RegistrySource.COMMERCIAL_REGISTER);
        assertThat(r.get().name()).isEqualTo("ДСК ЛИЗИНГ АД");
        assertThat(r.get().legalFormAbbr()).isEqualTo("АД");
        assertThat(r.get().managers()).extracting(Manager::identifier).containsExactly("1111111110", "7408177123");
        assertThat(r.get().managers()).extracting(Manager::role).containsExactly("Управители", "Представители");
    }

    @Test
    void manager_in_00070_is_read_from_person_element_as_in_the_real_tr_response() {
        // реален отговор (тестова среда, 2026-11-01): управителят е в <Person>, не в <Subject>
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("115806984", tr("E", "",
                record("00070", "Управители", "<Manager><Person IsForeignTraderText=\"0\"><Indent>5811064520</Indent>"
                        + "<Name>Милчо Джисов Караиванов</Name><IndentType>EGN</IndentType></Person></Manager>")));

        assertThat(r.orElseThrow().managers()).extracting(Manager::identifier).containsExactly("5811064520");
        assertThat(r.get().managers().get(0).name().fullName()).isEqualTo("Милчо Джисов Караиванов");
        assertThat(r.get().signing().managementIds()).containsExactly("5811064520");
        assertThat(r.get().status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
    }

    @Test
    void foundation_representative_in_00103_is_read_from_person_element() {
        // реален отговор (фондация 175054881, 2026-11-02): 00103 „Представляващи", лицето е в <Person>
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("175054881", tr("E", "",
                record("00103", "Представляващи", "<Representative103><Person Position=\"директор\" IsForeignTraderText=\"0\">"
                        + "<Indent>7311275390</Indent><Name>Биляна Стефанова Гяурова-Вегертседер</Name>"
                        + "<IndentType>EGN</IndentType></Person></Representative103>")));

        assertThat(r.orElseThrow().managers()).extracting(Manager::identifier).containsExactly("7311275390");
        assertThat(r.get().signing().representationIds()).containsExactly("7311275390");
    }

    @Test
    void extra_circumstances_returned_without_a_field_list_are_ignored() {
        // с tr-fetch-all-fields=true ТР връща всичко; четат се само познатите обстоятелства
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                representative("1111111110", "Иван Петров Георгиев", "EGN")
                        + record("00190", "Съдружници", "<Partner>" + subject("2222222220", "Съдружник Един", "EGN") + "</Partner>")
                        + record("00120", "Съвет на директорите", "<Board>" + subject("3333333330", "Член Съвет", "EGN") + "</Board>")));

        assertThat(r.orElseThrow().managers()).extracting(Manager::identifier).containsExactly("1111111110");
    }

    @Test
    void deduplicates_a_person_repeated_across_records_and_lists() {
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                representative("1212124563", "Огнян Траянов", "EGN")
                        + representative("1212124563", "Огнян Траянов", "EGN")
                        + record("00070", "Управители", "<Manager>" + subject("1212124563", "Огнян Траянов", "EGN") + "</Manager>")));

        assertThat(r.orElseThrow().managers()).hasSize(1);
        assertThat(r.get().signing().representationPeople()).isEqualTo(1);
        assertThat(r.get().signing().managementPeople()).isEqualTo(1);
    }

    @Test
    void foreigner_with_birth_date_is_returned_as_other() {
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                representative("1111111110", "Български Представител", "EGN")
                        + representative("1975-08-02", "Жолт Бакшай", "BirthDate")));

        assertThat(r.orElseThrow().managers()).extracting(Manager::identifier, Manager::identifierType)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("1111111110", "EGN"),
                        org.assertj.core.groups.Tuple.tuple("1975-08-02", "OTHER"));
        assertThat(r.get().representativeNationalIds()).containsExactly("1111111110");
        assertThat(r.get().signing().representationPeople()).isEqualTo(2);
        assertThat(r.get().signing().representationIds()).containsExactly("1111111110");
        assertThat(r.get().signing().unidentifiedPeople()).isEqualTo(1);
    }

    @Test
    void foreigner_with_unparseable_birth_date_has_empty_identifier() {
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                representative("xx", "Жолт Бакшай", "BirthDate")));

        assertThat(r.orElseThrow().managers()).extracting(Manager::identifier, Manager::identifierType)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("", "OTHER"));
    }

    @Test
    void foreigner_without_name_is_skipped() {
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                representative("1111111110", "Български Представител", "EGN")
                        + representative("1975-08-02", "", "BirthDate")));

        assertThat(r.orElseThrow().managers()).extracting(Manager::identifier).containsExactly("1111111110");
    }

    @Test
    void two_foreigners_same_birth_date_are_both_returned() {
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                representative("1975-08-02", "Жолт Бакшай", "BirthDate")
                        + representative("1975-08-02", "Иван Чужденец", "BirthDate")));

        assertThat(r.orElseThrow().managers()).hasSize(2);
    }

    @Test
    void lnch_representative_is_returned() {
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                representative("9999999999", "Чужд Представител", "LNCH")));

        assertThat(r.orElseThrow().managers()).extracting(Manager::identifierType).containsExactly("LNCH");
    }

    @Test
    void people_outside_the_main_subdeed_are_ignored() {
        Element response = el("<ActualStateResponseV3 xmlns=\"http://egov.bg/RegiX/AV/TR/ActualStateResponseV3\"><Deed>"
                + "<DeedStatus " + COMMON + ">N</DeedStatus><UIC " + COMMON + ">1</UIC>"
                + "<Subdeeds " + COMMON + "><Subdeed SubdeedStatus=\"A\" SubUICType=\"3\"><Records>"
                + representative("1111111110", "Управител На Клон", "EGN")
                + "</Records></Subdeed></Subdeeds></Deed></ActualStateResponseV3>");

        assertThat(RegixCommercialRegisterAdapter.mapTradeRegister("1", response).orElseThrow().managers()).isEmpty();
    }

    @Test
    void reads_representation_way_from_flags() {
        CommercialRegisterEntry r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                representative("1111111110", "А Б В", "EGN")
                        + record("00110", "Начин на представляване", "<WayOfRepresentation jointly=\"1\" severally=\"0\" otherWay=\"0\" />"))).orElseThrow();

        assertThat(r.signing().representationMode()).isEqualTo(RepresentationMode.JOINTLY);
        assertThat(r.wayOfRepresentation()).isEqualTo("Заедно");
    }

    @Test
    void severally_flag_is_enough_even_when_jointly_is_also_set() {
        CommercialRegisterEntry r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                record("00110", "Начин на представляване", "<WayOfRepresentation jointly=\"1\" severally=\"1\" otherWay=\"0\" />"))).orElseThrow();

        assertThat(r.signing().representationMode()).isEqualTo(RepresentationMode.SEVERALLY);
        assertThat(r.wayOfRepresentation()).isEqualTo("Заедно и Поотделно");
    }

    @Test
    void reads_management_way_from_free_text() {
        CommercialRegisterEntry r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                record("00080", "Начин на управление", "<WayOfManagement>Управителите управляват заедно</WayOfManagement>"))).orElseThrow();

        assertThat(r.signing().managementMode()).isEqualTo(RepresentationMode.JOINTLY);
        assertThat(r.wayOfManagement()).isEqualTo("Управителите управляват заедно");
    }

    @Test
    void ood_managers_take_the_way_of_representation_from_00110_when_00080_and_00100_are_absent() {
        // реален отговор (ЕИК 208934123, 2026-11-27): двама управители в 00070, „поотделно" в 00110
        String manager1 = "<Manager><Person IsForeignTraderText=\"0\"><Indent>8311303452</Indent>"
                + "<Name>Елена Илиева Калинова</Name><IndentType>EGN</IndentType></Person></Manager>";
        String manager2 = "<Manager><Person IsForeignTraderText=\"0\"><Indent>8209225587</Indent>"
                + "<Name>Пламен Тодоров Калинов</Name><IndentType>EGN</IndentType></Person></Manager>";
        CommercialRegisterEntry r = RegixCommercialRegisterAdapter.mapTradeRegister("208934123", tr("N", "",
                record("00070", "Управители", manager1) + record("00070", "Управители", manager2)
                        + record("00110", "Начин на представляване",
                                "<WayOfRepresentation jointly=\"0\" severally=\"1\" otherWay=\"0\"/>"))).orElseThrow();

        assertThat(r.signing().managementIds()).containsExactly("8311303452", "8209225587");
        assertThat(r.signing().managementMode()).isEqualTo(RepresentationMode.SEVERALLY);
        assertThat(r.wayOfManagement()).isNull(); // показваният текст за 00080 не се измисля
    }

    @Test
    void way_of_representation_is_not_borrowed_when_separate_representatives_exist() {
        CommercialRegisterEntry r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                record("00070", "Управители", "<Manager>" + subject("1111111110", "А Б В", "EGN") + "</Manager>")
                        + representative("2222222220", "Г Д Е", "EGN")
                        + record("00110", "Начин на представляване",
                                "<WayOfRepresentation jointly=\"0\" severally=\"1\" otherWay=\"0\"/>"))).orElseThrow();

        assertThat(r.signing().managementMode()).isEqualTo(RepresentationMode.UNKNOWN);
        assertThat(r.signing().representationMode()).isEqualTo(RepresentationMode.SEVERALLY);
    }

    @Test
    void missing_way_is_unknown() {
        CommercialRegisterEntry r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                representative("1111111110", "А Б В", "EGN"))).orElseThrow();

        assertThat(r.signing().representationMode()).isEqualTo(RepresentationMode.UNKNOWN);
        assertThat(r.wayOfRepresentation()).isNull();
    }

    @Test
    void closed_deed_is_reported_as_deleted_even_when_company_name_is_absent() {
        Element response = el("<ActualStateResponseV3 xmlns=\"http://egov.bg/RegiX/AV/TR/ActualStateResponseV3\"><Deed>"
                + "<DeedStatus " + COMMON + ">C</DeedStatus><UIC " + COMMON + ">2</UIC></Deed></ActualStateResponseV3>");

        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("2", response);

        assertThat(r).isPresent();
        assertThat(r.get().status()).isEqualTo(RegistrySubjectStatus.DELETED);
        assertThat(r.get().name()).isEmpty();
    }

    @Test
    void reregistered_closed_deed_is_deleted_and_reregistered_open_is_active() {
        assertThat(RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("L", "", "")).orElseThrow().status())
                .isEqualTo(RegistrySubjectStatus.DELETED);
        assertThat(RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("E", "", "")).orElseThrow().status())
                .isEqualTo(RegistrySubjectStatus.ACTIVE);
    }

    @Test
    void deletion_record_marks_the_company_deleted_even_when_the_deed_is_still_open() {
        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N", "",
                record("00270", "Заличаване на търговеца", "<Deletion>2020-01-01</Deletion>")));
        Optional<CommercialRegisterEntry> closure = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("E", "",
                record("00273", "Закриване на партида", "<Closure>2020-01-01</Closure>")));

        assertThat(r.orElseThrow().status()).isEqualTo(RegistrySubjectStatus.DELETED);
        assertThat(closure.orElseThrow().status()).isEqualTo(RegistrySubjectStatus.DELETED);
    }

    @Test
    void liquidation_or_insolvency_is_reported_but_does_not_change_status() {
        CommercialRegisterEntry r = RegixCommercialRegisterAdapter.mapTradeRegister("1", tr("N",
                "<LiquidationOrInsolvency " + COMMON + ">Insolvency</LiquidationOrInsolvency>", "")).orElseThrow();

        assertThat(r.liquidationOrInsolvency()).isEqualTo("Insolvency");
        assertThat(r.status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
    }

    @Test
    void empty_tr_response_yields_empty_so_bulstat_is_tried() {
        assertThat(RegixCommercialRegisterAdapter.mapTradeRegister("4",
                el("<ActualStateResponseV3 xmlns=\"http://egov.bg/RegiX/AV/TR/ActualStateResponseV3\"/>"))).isEmpty();
        assertThat(RegixCommercialRegisterAdapter.mapTradeRegister("4",
                el("<ActualStateResponseV3 xmlns=\"http://egov.bg/RegiX/AV/TR/ActualStateResponseV3\"><Deed/></ActualStateResponseV3>"))).isEmpty();
    }

    // --- БУЛСТАТ (GetStateOfPlay) --------------------------------------------------------------

    @Test
    void maps_bulstat_name_and_managers_skipping_erased_entries() {
        Element response = el("<StateOfPlay xmlns=\"http://www.bulstat.bg/StateOfPlay\">"
                + "<Subject><LegalEntitySubject><CyrillicFullName>АМПЕРЕЛ ООД</CyrillicFullName></LegalEntitySubject>"
                + "<Managers><RelatedSubject><NaturalPersonSubject><EGN>6908080808</EGN><CyrillicName>Мария Георгиева</CyrillicName></NaturalPersonSubject></RelatedSubject></Managers>"
                + "<Managers><OperationType>erase</OperationType><RelatedSubject><NaturalPersonSubject><EGN>7008080808</EGN><CyrillicName>Стар Управител</CyrillicName></NaturalPersonSubject></RelatedSubject></Managers>"
                + "</Subject></StateOfPlay>");

        Optional<CommercialRegisterEntry> r = RegixCommercialRegisterAdapter.mapBulstat("1212120908", response);

        assertThat(r).isPresent();
        assertThat(r.get().name()).isEqualTo("АМПЕРЕЛ ООД");
        assertThat(r.get().source()).isEqualTo(RegistrySource.BULSTAT);
        assertThat(r.get().status()).isEqualTo(RegistrySubjectStatus.ACTIVE);
        assertThat(r.get().managers()).hasSize(1);
        assertThat(r.get().managers().get(0).identifier()).isEqualTo("6908080808");
    }

    @Test
    void bulstat_without_name_yields_empty() {
        assertThat(RegixCommercialRegisterAdapter.mapBulstat("1",
                el("<StateOfPlay xmlns=\"http://www.bulstat.bg/StateOfPlay\"><Subject/></StateOfPlay>"))).isEmpty();
    }
}
