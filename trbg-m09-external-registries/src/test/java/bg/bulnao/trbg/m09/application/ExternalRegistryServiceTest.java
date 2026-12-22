package bg.bulnao.trbg.m09.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m09.domain.CivilRegistryRecord;
import bg.bulnao.trbg.m09.domain.CommercialRegisterEntry;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.domain.RegistrySource;
import bg.bulnao.trbg.m09.domain.ForeignerRegistryRecord;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.domain.RegixUnavailableException;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject.SubjectStatus;
import bg.bulnao.trbg.m09.port.in.VerifyLegalRepresentation;
import bg.bulnao.trbg.m09.port.out.CivilRegistryPort;
import bg.bulnao.trbg.m09.port.out.CommercialRegisterPort;
import bg.bulnao.trbg.m09.port.out.ForeignerRegistryPort;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExternalRegistryServiceTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    private final CommercialRegisterPort commercial = mock(CommercialRegisterPort.class);
    private final CivilRegistryPort civil = mock(CivilRegistryPort.class);
    private final ForeignerRegistryPort foreigner = mock(ForeignerRegistryPort.class);
    private final AppendJournalEntry journal = mock(AppendJournalEntry.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private ExternalRegistryService service;
    private final RegistryIdentifier recordId = RegistryIdentifier.generate();

    @BeforeEach
    void setUp() {
        service = new ExternalRegistryService(commercial, civil, foreigner, journal, transactions, true, false);
    }

    @ParameterizedTest
    @CsvSource({TransactionSynchronization.STATUS_ROLLED_BACK + ",2", TransactionSynchronization.STATUS_COMMITTED + ",1"})
    void a_query_is_journaled_again_only_when_the_callers_transaction_rolls_back(int status, int appends) {
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.verify(recordId, "BG123", "1234567890", ACTOR);
            TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(status));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verify(journal, times(appends)).append(any(), any());
    }

    private static CommercialRegisterEntry activeEntity(String code, String representativeNationalId) {
        return new CommercialRegisterEntry(code, "ACME", "ООД", "Дружество с ограничена отговорност",
                null, null, RegistrySubjectStatus.ACTIVE, RegistrySource.COMMERCIAL_REGISTER,
                List.of(new Manager(representativeNationalId, "EGN", PersonName.ofFullName("Иван Иванов"), "Представители")));
    }

    @Test
    void verify_confirms_when_national_id_is_a_listed_representative() {
        when(commercial.lookup(eq("BG123"), any())).thenReturn(Optional.of(activeEntity("BG123", "1234567890")));

        assertThat(service.verify(recordId, "BG123", "1234567890", ACTOR))
                .isEqualTo(VerifyLegalRepresentation.Outcome.CONFIRMED);
        verify(journal).append(any(), any());
    }

    @Test
    void verify_does_not_confirm_when_national_id_is_not_a_listed_representative() {
        when(commercial.lookup(eq("BG123"), any())).thenReturn(Optional.of(activeEntity("BG123", "1234567890")));

        assertThat(service.verify(recordId, "BG123", "9999999999", ACTOR))
                .isEqualTo(VerifyLegalRepresentation.Outcome.NOT_CONFIRMED);
    }

    @Test
    void check_natural_person_returns_deceased_from_civil_registry() {
        when(civil.lookup(eq("1234567890-DECEASED"), any())).thenReturn(Optional.of(new CivilRegistryRecord(
                "1234567890-DECEASED", PersonName.ofFullName("Иван Иванов"), null, LocalDate.now(),
                RegistrySubjectStatus.DECEASED, Instant.now())));

        assertThat(service.checkNaturalPerson(recordId, "1234567890-DECEASED", "EGN", ACTOR))
                .isEqualTo(RegistrySubjectStatus.DECEASED);
    }

    @Test
    void degraded_mode_returns_unavailable_and_still_journals_when_adapter_throws() {
        when(civil.lookup(any(), any())).thenThrow(new RuntimeException("RegiX timeout"));

        assertThat(service.checkNaturalPerson(recordId, "1234567890", "EGN", ACTOR))
                .isEqualTo(RegistrySubjectStatus.UNAVAILABLE);
        verify(journal).append(any(), any());
    }

    @ParameterizedTest
    @CsvSource({"LNZ,false", "LNCH,false", "EGN,true"})
    void the_declared_type_not_the_checksum_chooses_the_registry(String declaredType, boolean civilRegistry) {
        String number = "7501010010"; // минава контролната сума на ЕГН

        service.checkNaturalPerson(recordId, number, declaredType, ACTOR);

        verify(civil, times(civilRegistry ? 1 : 0)).lookup(eq(number), any());
        verify(foreigner, times(civilRegistry ? 0 : 1)).lookup(eq(number), any());
    }

    @ParameterizedTest
    @CsvSource({"OTHER,1975-08-02", "XYZ,7501010010"})
    void a_type_without_a_registry_is_not_queried(String declaredType, String identifier) {
        assertThat(service.checkNaturalPerson(recordId, identifier, declaredType, ACTOR))
                .isEqualTo(RegistrySubjectStatus.UNAVAILABLE);

        verifyNoInteractions(civil, foreigner, journal);
    }

    @Test
    void check_natural_person_routes_lnch_to_foreigner_registry() {
        String lnch = "9013171235"; // валиден ЛНЧ (виж BgNationalIdentifiersTest)
        when(foreigner.lookup(eq(lnch), any())).thenReturn(Optional.of(new ForeignerRegistryRecord(
                lnch, PersonName.ofFullName("Джон Доу"), LocalDate.of(1980, 1, 1), LocalDate.now(), "DEU",
                RegistrySubjectStatus.DECEASED, Instant.now())));

        assertThat(service.checkNaturalPerson(recordId, lnch, "LNZ", ACTOR)).isEqualTo(RegistrySubjectStatus.DECEASED);
        verify(foreigner).lookup(eq(lnch), any());
        verify(civil, org.mockito.Mockito.never()).lookup(any(), any());
    }

    @Test
    void check_legal_entity_returns_current_representatives_for_reconciliation_sync() {
        when(commercial.lookup(eq("BG123"), any())).thenReturn(Optional.of(activeEntity("BG123", "1234567890")));

        var status = service.checkLegalEntity(recordId, "BG123", ACTOR);

        assertThat(status.found()).isTrue();
        assertThat(status.representatives()).extracting(Manager::identifier).containsExactly("1234567890");
    }

    @Test
    void lookup_legal_entity_flags_terminal_for_deleted_status() {
        CommercialRegisterEntry deleted = new CommercialRegisterEntry("2", "", null, null, null, null,
                RegistrySubjectStatus.DELETED, RegistrySource.COMMERCIAL_REGISTER, List.of());
        when(commercial.lookup(eq("2"), any())).thenReturn(Optional.of(deleted));

        Optional<LookupRegistrySubject.LegalEntity> view = service.lookupLegalEntity("2",
                LookupContext.registration(null, "eik:2", null), ACTOR);

        assertThat(view).isPresent();
        assertThat(view.get().terminal()).isTrue();
        verify(journal).append(any(), any());
    }

    @Test
    void lookup_natural_person_skips_regix_for_third_identifier_type() {
        Optional<LookupRegistrySubject.NaturalPerson> view = service.lookupNaturalPerson(
                "1985-06-25", "OTHER", LookupContext.registration(null, "id:OTHER", null), ACTOR);

        assertThat(view).isEmpty();
        verify(civil, org.mockito.Mockito.never()).lookup(any(), any());
        verify(foreigner, org.mockito.Mockito.never()).lookup(any(), any());
        verify(journal, org.mockito.Mockito.never()).append(any(), any());
    }

    @Test
    void check_person_alive_returns_terminal_when_deceased() {
        when(civil.lookup(eq("1234567890"), any())).thenReturn(Optional.of(new CivilRegistryRecord(
                "1234567890", PersonName.ofFullName("Иван Иванов"), null, LocalDate.now(),
                RegistrySubjectStatus.DECEASED, Instant.now())));

        assertThat(service.checkPersonAlive("1234567890", "EGN",
                LookupContext.registration(recordId, "n/a", null), ACTOR)).isEqualTo(SubjectStatus.TERMINAL);
    }

    @Test
    void check_person_alive_returns_ok_when_not_found() {
        when(civil.lookup(eq("1234567890"), any())).thenReturn(Optional.empty());

        assertThat(service.checkPersonAlive("1234567890", "EGN",
                LookupContext.registration(recordId, "n/a", null), ACTOR)).isEqualTo(SubjectStatus.OK);
    }

    @Test
    void check_person_alive_returns_unavailable_when_port_throws() {
        when(civil.lookup(any(), any())).thenThrow(new RegixUnavailableException("RegiX down"));

        assertThat(service.checkPersonAlive("1234567890", "EGN",
                LookupContext.registration(recordId, "n/a", null), ACTOR)).isEqualTo(SubjectStatus.UNAVAILABLE);
        verify(journal).append(any(), any());
    }

    @Test
    void check_entity_alive_returns_terminal_when_deleted() {
        CommercialRegisterEntry deleted = new CommercialRegisterEntry("2", "", null, null, null, null,
                RegistrySubjectStatus.DELETED, RegistrySource.COMMERCIAL_REGISTER, List.of());
        when(commercial.lookup(eq("2"), any())).thenReturn(Optional.of(deleted));

        assertThat(service.checkEntityAlive("2", LookupContext.registration(recordId, "n/a", null), ACTOR).status())
                .isEqualTo(SubjectStatus.TERMINAL);
    }

    @Test
    void check_entity_alive_returns_unavailable_when_port_throws() {
        when(commercial.lookup(any(), any())).thenThrow(new RegixUnavailableException("RegiX down"));

        assertThat(service.checkEntityAlive("2", LookupContext.registration(recordId, "n/a", null), ACTOR).status())
                .isEqualTo(SubjectStatus.UNAVAILABLE);
    }

    @Test
    void check_entity_alive_returns_representative_national_ids_when_found() {
        when(commercial.lookup(eq("BG123"), any())).thenReturn(Optional.of(activeEntity("BG123", "1234567890")));

        LookupRegistrySubject.EntityStatus status = service.checkEntityAlive("BG123",
                LookupContext.registration(recordId, "n/a", null), ACTOR);

        assertThat(status.found()).isTrue();
        assertThat(status.representativeNationalIds()).containsExactly("1234567890");
    }

    @Test
    void natural_person_checks_are_skipped_entirely_when_disabled_by_flag() {
        ExternalRegistryService disabled = new ExternalRegistryService(commercial, civil, foreigner, journal, transactions, false, false);

        assertThat(disabled.checkPersonAlive("1234567890", "EGN",
                LookupContext.registration(recordId, "n/a", null), ACTOR)).isEqualTo(SubjectStatus.OK);
        assertThat(disabled.checkNaturalPerson(recordId, "1234567890", "EGN", ACTOR)).isEqualTo(RegistrySubjectStatus.UNAVAILABLE);
        verify(civil, org.mockito.Mockito.never()).lookup(any(), any());
        verify(journal, org.mockito.Mockito.never()).append(any(), any());
    }

    @Test
    void check_entity_alive_returns_unavailable_when_skip_tr_is_enabled_instead_of_trusting_bulstat_always_active() {
        // skip-tr бута lookup() само през БУЛСТАТ, който никога не връща терминален статус —
        // checkEntityAlive не бива тихо да приеме "жив" в тази конфигурация, а трябва да откаже
        // да потвърди (UNAVAILABLE), без изобщо да пита lookup().
        ExternalRegistryService skipTr = new ExternalRegistryService(commercial, civil, foreigner, journal, transactions, true, true);

        assertThat(skipTr.checkEntityAlive("2", LookupContext.registration(recordId, "n/a", null), ACTOR).status())
                .isEqualTo(SubjectStatus.UNAVAILABLE);
        verify(commercial, org.mockito.Mockito.never()).lookup(any(), any());
        verify(journal).append(any(), any());
    }
}
