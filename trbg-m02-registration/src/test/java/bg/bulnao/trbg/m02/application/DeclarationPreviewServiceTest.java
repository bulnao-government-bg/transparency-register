package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m02.domain.event.DeclarationSealed;
import bg.bulnao.trbg.m02.port.in.GetSigningRequirement;
import bg.bulnao.trbg.m02.port.out.DeclarationSealRepository;
import bg.bulnao.trbg.m09.domain.RepresentationMode;
import bg.bulnao.trbg.m09.domain.SigningInfo;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DeclarationPreviewServiceTest {

    private final DeclarationSealRepository seals = mock(DeclarationSealRepository.class);
    private final AppendJournalEntry journal = mock(AppendJournalEntry.class);
    private final FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
    private final LookupRegistrySubject lookup = mock(LookupRegistrySubject.class);

    private DeclarationPreviewService service(Path tempDir) {
        return new DeclarationPreviewService(findRegistryRecord, mock(ReadNomenclature.class), seals,
                new SealCertificateProvider(tempDir.resolve("seal.p12").toString(), "test-password"),
                lookup, journal, mock(org.springframework.transaction.PlatformTransactionManager.class));
    }

    @Test
    void rejects_generate_and_requirement_for_registered_record(@TempDir Path tempDir) {
        UUID accountId = UUID.randomUUID();
        RegistryRecord draft = naturalPersonRecord(accountId, null);
        RegistryRecord record = RegistryRecord.restore(draft.id(), EntryType.NATURAL_PERSON, draft.particulars(), null,
                List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
                RegistrationStatus.REGISTERED, null, null, accountId, null);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> service(tempDir).generate(record.id(), accountId, "x", "1234567890"))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> service(tempDir).get(record.id(), accountId, "x", Actor.AutomatedSystem.TRBG))
                .isInstanceOf(DomainException.class);
        verify(seals, never()).save(any(), anyString(), anyString(), any(byte[].class));
        verifyNoInteractions(journal);
    }

    @Test
    void generates_a_signed_pdf_and_persists_its_seal(@TempDir Path tempDir) throws IOException {
        UUID accountId = UUID.randomUUID();
        RegistryRecord record = naturalPersonRecord(accountId, null);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));

        byte[] pdf = service(tempDir).generate(record.id(), accountId, "irrelevant", "1234567890");

        assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getSignatureDictionaries()).hasSize(1);
            String text = new PDFTextStripper().getText(doc);
            assertThat(text).contains("Иван").contains("Иванов").contains("1234567890").contains("ДЕКЛАРАЦИЯ");
            // Визуалната кутия на печата остава част от страницата — PAdES не бива да я поврежда.
            assertThat(text).contains("ЕЛЕКТРОНЕН ПЕЧАТ");
        }
        verify(seals).save(eq(record.id()), eq("1234567890"), anyString(), any(byte[].class));
        verify(journal).append(any(DeclarationSealed.class), anyString());
    }

    @Test
    void a_long_description_and_unsupported_characters_are_printed_in_full(@TempDir Path tempDir) throws IOException {
        UUID accountId = UUID.randomUUID();
        RegistryRecord draft = naturalPersonRecord(accountId, null);
        StringBuilder words = new StringBuilder("а → б \uF0B7 точка \uD83D\uDE00 край\u200B\nнов\tред ");
        for (int i = 0; words.length() < 3990; i++) {
            words.append("дума").append(i).append(' ');
        }
        RegistryRecord record = RegistryRecord.restore(draft.id(), EntryType.NATURAL_PERSON, draft.particulars(), null,
                List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), words.toString())),
                draft.status(), null, null, accountId, null);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));

        byte[] pdf = service(tempDir).generate(record.id(), accountId, "x", "1234567890");

        try (PDDocument doc = Loader.loadPDF(pdf)) {
            float[] lowest = {Float.MAX_VALUE};
            PDFTextStripper stripper = new PDFTextStripper() {
                @Override
                protected void writeString(String s, List<org.apache.pdfbox.text.TextPosition> positions) throws IOException {
                    positions.forEach(p -> lowest[0] = Math.min(lowest[0], p.getTextMatrix().getTranslateY()));
                    super.writeString(s, positions);
                }
            };
            String text = stripper.getText(doc).replaceAll("\\s+", " ");
            assertThat(text).contains("а -> б • точка ? край нов ред");
            assertThat(text).contains(words.substring(words.lastIndexOf("дума")).trim());
            assertThat(lowest[0]).isGreaterThan(50f); // нищо под долното поле
        }
    }

    @Test
    void generates_separate_seal_per_signer(@TempDir Path tempDir) throws IOException {
        UUID accountId = UUID.randomUUID();
        RegistryRecord record = legalEntityRecord(accountId);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));
        DeclarationPreviewService service = service(tempDir);

        byte[] a = service.generate(record.id(), accountId, "x", "1111111111");
        byte[] b = service.generate(record.id(), accountId, "x", "2222222222");

        ArgumentCaptor<String> hashes = ArgumentCaptor.forClass(String.class);
        verify(seals, times(2)).save(eq(record.id()), anyString(), hashes.capture(), any(byte[].class));
        assertThat(hashes.getAllValues().get(0)).isNotEqualTo(hashes.getAllValues().get(1));
        try (PDDocument da = Loader.loadPDF(a); PDDocument db = Loader.loadPDF(b)) {
            assertThat(new PDFTextStripper().getText(da)).contains("Първан Първанов");
            assertThat(new PDFTextStripper().getText(db)).contains("Втора Второва");
        }
    }

    @Test
    void reuses_existing_seal_for_same_signer(@TempDir Path tempDir) {
        UUID accountId = UUID.randomUUID();
        RegistryRecord record = naturalPersonRecord(accountId, null);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));
        byte[] stored = "%PDF-already-sealed".getBytes(StandardCharsets.US_ASCII);
        when(seals.find(record.id(), "1234567890"))
                .thenReturn(Optional.of(new DeclarationSealRepository.Seal("h", stored, java.time.Instant.now())));

        byte[] pdf = service(tempDir).generate(record.id(), accountId, "x", "1234567890");

        assertThat(pdf).isEqualTo(stored);
        verify(seals, never()).save(any(), anyString(), anyString(), any(byte[].class));
        verifyNoInteractions(journal);
    }

    @Test
    void a_seal_older_than_the_last_change_is_replaced(@TempDir Path tempDir) {
        UUID accountId = UUID.randomUUID();
        RegistryRecord record = naturalPersonRecord(accountId, null);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));
        byte[] stored = "%PDF-already-sealed".getBytes(StandardCharsets.US_ASCII);
        when(seals.find(record.id(), "1234567890")).thenReturn(Optional.of(new DeclarationSealRepository.Seal(
                "h", stored, record.lastModifiedAt().minusSeconds(1))));

        assertThat(service(tempDir).generate(record.id(), accountId, "x", "1234567890")).isNotEqualTo(stored);
        verify(seals).save(eq(record.id()), eq("1234567890"), anyString(), any(byte[].class));
    }

    /** Кубичното премерване отнемаше 7–26 секунди за такова описание. */
    @Test
    void a_long_word_without_spaces_is_wrapped_quickly_and_in_full(@TempDir Path tempDir) {
        UUID accountId = UUID.randomUUID();
        RegistryRecord draft = naturalPersonRecord(accountId, null);
        RegistryRecord record = RegistryRecord.restore(draft.id(), EntryType.NATURAL_PERSON, draft.particulars(), null,
                List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "Щ".repeat(4000))),
                draft.status(), null, null, accountId, null);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));

        byte[] pdf = org.junit.jupiter.api.Assertions.assertTimeout(java.time.Duration.ofSeconds(5),
                () -> service(tempDir).generate(record.id(), accountId, "x", "1234567890"));

        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc).chars().filter(c -> c == 'Щ').count()).isGreaterThanOrEqualTo(4000);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void rejects_signer_outside_record(@TempDir Path tempDir) {
        UUID accountId = UUID.randomUUID();
        RegistryRecord record = legalEntityRecord(accountId);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> service(tempDir).generate(record.id(), accountId, "x", "9999999999"))
                .isInstanceOf(DomainException.class).hasMessage("Няма такъв представляващ в партидата.");
        verifyNoInteractions(journal);
    }

    @Test
    void ignores_legacy_record_seal(@TempDir Path tempDir) {
        UUID accountId = UUID.randomUUID();
        byte[] legacy = "%PDF-legacy".getBytes(StandardCharsets.US_ASCII);
        RegistryRecord record = naturalPersonRecord(accountId, legacy);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));

        byte[] pdf = service(tempDir).generate(record.id(), accountId, "x", "1234567890");

        assertThat(pdf).isNotEqualTo(legacy);
        verify(seals).save(eq(record.id()), eq("1234567890"), anyString(), any(byte[].class));
    }

    @Test
    void requirement_for_natural_person_lists_self(@TempDir Path tempDir) {
        UUID accountId = UUID.randomUUID();
        RegistryRecord record = naturalPersonRecord(accountId, null);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));

        var req = service(tempDir).get(record.id(), accountId, "x", Actor.AutomatedSystem.TRBG);

        assertThat(req.signers()).extracting(GetSigningRequirement.Signer::identifier).containsExactly("1234567890");
        assertThat(req.hint()).isEqualTo("Подпишете декларацията с квалифициран електронен подпис.");
        verifyNoInteractions(lookup);
    }

    @Test
    void requirement_for_legal_entity_uses_tr_signing_info(@TempDir Path tempDir) {
        UUID accountId = UUID.randomUUID();
        RegistryRecord record = legalEntityRecord(accountId);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));
        List<String> ids = List.of("1111111111", "2222222222");
        when(lookup.checkEntityAlive(any(), any(), any())).thenReturn(new LookupRegistrySubject.EntityStatus(
                LookupRegistrySubject.SubjectStatus.OK, true, ids,
                new SigningInfo(RepresentationMode.UNKNOWN, 0, List.of(), RepresentationMode.JOINTLY, 2, ids)));

        var req = service(tempDir).get(record.id(), accountId, "x", Actor.AutomatedSystem.TRBG);

        assertThat(req.signers()).hasSize(2);
        assertThat(req.hint()).isEqualTo("Необходими са декларации от всички изброени представляващи.");
    }

    @Test
    void throws_when_account_does_not_own_the_record(@TempDir Path tempDir) {
        RegistryRecord record = naturalPersonRecord(UUID.randomUUID(), null);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> service(tempDir).generate(record.id(), UUID.randomUUID(), "0000000000", "1234567890"))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void throws_when_record_not_found(@TempDir Path tempDir) {
        RegistryIdentifier id = RegistryIdentifier.generate();
        when(findRegistryRecord.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service(tempDir).generate(id, UUID.randomUUID(), "0000000000", "1234567890"))
                .isInstanceOf(DomainException.class);
    }

    private static Person foreign() {
        return new Person("OTHER", "1975-08-02", "Жолт", Optional.empty(), "Бакшай", Optional.of("REGIX"));
    }

    private static RegistryRecord entityWith(List<Person> reps) {
        EntityIdentity identity = new EntityIdentity("BG", "Агенция по вписванията", "123456789", "ACME EOOD");
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.LEGAL_ENTITY,
                new LegalEntityParticulars(identity, reps, "a@example.bg", "+359888000000", 1), null,
                List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
                RegistrationStatus.DRAFT, null, null, UUID.randomUUID(), null);
    }

    @Test
    void signers_exclude_foreign_when_a_national_id_representative_exists() {
        Person egn = new Person("EGN", "1111111111", "Първан", Optional.empty(), "Първанов");
        assertThat(DeclarationPreviewService.signers(entityWith(List.of(egn, foreign())))).containsExactly(egn);
    }

    @Test
    void signers_keep_foreign_when_all_representatives_are_foreign() {
        assertThat(DeclarationPreviewService.signers(entityWith(List.of(foreign())))).containsExactly(foreign());
    }

    private static RegistryRecord naturalPersonRecord(UUID accountId, byte[] legacySealedDocument) {
        Person person = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        Particulars particulars = new NaturalPersonParticulars(person, "ivan@example.bg", "+359888000000", Optional.empty());
        List<DraftActReference> draftActs =
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п"));
        if (legacySealedDocument == null) {
            return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON, particulars, null,
                    List.of("09"), List.of("1400"), draftActs, RegistrationStatus.DRAFT, null, null, accountId, null);
        }
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON, particulars, null,
                List.of("09"), List.of("1400"), draftActs, RegistrationStatus.DRAFT, null, null, accountId,
                "already-hash", legacySealedDocument);
    }

    private static RegistryRecord legalEntityRecord(UUID accountId) {
        Person p1 = new Person("EGN", "1111111111", "Първан", Optional.empty(), "Първанов");
        Person p2 = new Person("EGN", "2222222222", "Втора", Optional.empty(), "Второва");
        EntityIdentity identity = new EntityIdentity("BG", "Агенция по вписванията", "123456789", "ACME EOOD");
        Particulars particulars = new LegalEntityParticulars(identity, List.of(p1, p2), "a@example.bg", "+359888000000", 1);
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.LEGAL_ENTITY, particulars, null,
                List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
                RegistrationStatus.DRAFT, null, null, accountId, null);
    }
}
