package bg.bulnao.trbg.m06.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m06.domain.CertificateContent;
import bg.bulnao.trbg.m06.domain.CertificateOfRegistration;
import bg.bulnao.trbg.m06.port.out.IssuedCertificateRepository;
import bg.bulnao.trbg.m06.port.out.RenderCertificatePdf;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Покрива основния поток + новото: PDF се генерира само веднъж, преизползва се докато
 * снимката на партидата не се промени (виж {@code CertificateService#issueFor}). */
class CertificateServiceTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;
    private static final String BASE_URL = "http://192.0.2.10:8080";

    private final FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
    private final IssuedCertificateRepository repository = mock(IssuedCertificateRepository.class);
    private final AppendJournalEntry journal = mock(AppendJournalEntry.class);
    private final ReadJournal readJournal = mock(ReadJournal.class);
    private final ReadNomenclature readNomenclature = mock(ReadNomenclature.class);
    private final RenderCertificatePdf renderCertificatePdf = mock(RenderCertificatePdf.class);
    private CertificateService service;
    private SealCertificateProvider certProvider;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        certProvider = new SealCertificateProvider(
                tempDir.resolve("seal.p12").toString(), "test-password");
        service = new CertificateService(findRegistryRecord, repository, journal,
                readJournal, readNomenclature, renderCertificatePdf, certProvider, BASE_URL);
    }

    /** Реален, минимален валиден PDF (не суров байт placeholder) — CertificateService вече
     * подпечатва реално с PDFBox/CMS (виж {@code CertificatePdfSigner}), което изисква
     * well-formed PDF вход, не произволни байтове. */
    private static byte[] minimalPdf() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            doc.addPage(new PDPage());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }

    /** Малко реално PNG — appearance изображението на печата (виж CertificatePdfSigner.seal),
     * не произволни байтове (ImageIO трябва да го декодира). */
    private static byte[] minimalSealImage() throws IOException {
        var image = new java.awt.image.BufferedImage(10, 10, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "PNG", out);
        return out.toByteArray();
    }

    @Test
    void issue_renders_pdf_and_saves_when_no_prior_certificate_exists() throws IOException {
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 1);
        RegistryRecord record = naturalPersonRecord(number, RegistrationStatus.REGISTERED);
        when(findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of(record));
        when(findRegistryRecord.findByStatus(RegistrationStatus.DEREGISTERED)).thenReturn(List.of());
        when(repository.findLatestByRegistryRecordId(record.id())).thenReturn(Optional.empty());
        when(readJournal.readChain(record.id())).thenReturn(List.of());
        when(renderCertificatePdf.render(any(CertificateContent.class))).thenReturn(minimalPdf());
        when(renderCertificatePdf.renderSealWidgetImage(any(CertificateContent.class))).thenReturn(minimalSealImage());

        CertificateOfRegistration certificate = service.issue(number.value(), ACTOR);

        assertThat(certificate.snapshot().registrationNumber()).isEqualTo(number.value());
        assertThat(certificate.registryRecordId()).isEqualTo(record.id());
        try (PDDocument signed = Loader.loadPDF(certificate.document())) {
            assertThat(signed.getSignatureDictionaries()).hasSize(1);
        }
        verify(repository).save(certificate);
        verify(journal).append(any(), any());
        verify(renderCertificatePdf).render(any(CertificateContent.class));
    }

    @Test
    void issue_locks_the_partida_chain_before_reading_the_latest_certificate() throws IOException {
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 4);
        RegistryRecord record = naturalPersonRecord(number, RegistrationStatus.REGISTERED);
        when(repository.findLatestByRegistryRecordId(record.id())).thenReturn(Optional.of(new CertificateOfRegistration(
                UUID.randomUUID(), java.time.Instant.now(), PublicPortalService.toPublicEntry(record), record.id(),
                new CertificatePdfSigner(certProvider).seal(minimalPdf(), minimalSealImage()))));

        service.issue(record, ACTOR);

        var order = inOrder(journal, repository);
        order.verify(journal).lockChain(record.id());
        order.verify(repository).findLatestByRegistryRecordId(record.id());
    }

    @Test
    void issue_reuses_prior_certificate_when_snapshot_and_seal_are_unchanged(@TempDir Path otherSeal) throws IOException {
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 2);
        RegistryRecord record = naturalPersonRecord(number, RegistrationStatus.REGISTERED);
        CertificateOfRegistration existing = new CertificateOfRegistration(UUID.randomUUID(),
                java.time.Instant.now(), PublicPortalService.toPublicEntry(record), record.id(),
                new CertificatePdfSigner(certProvider).seal(minimalPdf(), minimalSealImage()));
        when(repository.findLatestByRegistryRecordId(record.id())).thenReturn(Optional.of(existing));

        CertificateOfRegistration result = service.issue(record, ACTOR);

        assertThat(result).isEqualTo(existing);
        verify(renderCertificatePdf, never()).render(any());
        verify(repository, never()).save(any());
        verify(journal, never()).append(any(), any());

        // Същата партида, но печатът е сменен: старото удостоверение вече не се връща.
        when(renderCertificatePdf.render(any(CertificateContent.class))).thenReturn(minimalPdf());
        when(renderCertificatePdf.renderSealWidgetImage(any(CertificateContent.class))).thenReturn(minimalSealImage());
        var resealed = new CertificateService(findRegistryRecord, repository, journal, readJournal, readNomenclature,
                renderCertificatePdf, new SealCertificateProvider(otherSeal.resolve("s.p12").toString(), "x"), BASE_URL);
        assertThat(resealed.issue(record, ACTOR)).isNotEqualTo(existing);
    }

    @Test
    void issue_renders_new_pdf_when_snapshot_changed_since_last_certificate() throws IOException {
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 3);
        RegistryRecord record = naturalPersonRecord(number, RegistrationStatus.REGISTERED);
        var differentSnapshot = new bg.bulnao.trbg.m06.domain.PublicRegistryEntry(
                number.value(), EntryType.NATURAL_PERSON, RegistrationStatus.REGISTERED,
                "Старо Име", List.of(), null, List.of("09"), List.of("1400"), false, null, null, null, List.of());
        CertificateOfRegistration stale = new CertificateOfRegistration(UUID.randomUUID(),
                java.time.Instant.now(), differentSnapshot, record.id(), new byte[]{1});
        when(repository.findLatestByRegistryRecordId(record.id())).thenReturn(Optional.of(stale));
        when(readJournal.readChain(record.id())).thenReturn(List.of());
        when(renderCertificatePdf.render(any(CertificateContent.class))).thenReturn(minimalPdf());
        when(renderCertificatePdf.renderSealWidgetImage(any(CertificateContent.class))).thenReturn(minimalSealImage());

        CertificateOfRegistration result = service.issue(record, ACTOR);

        assertThat(result).isNotEqualTo(stale);
        try (PDDocument signed = Loader.loadPDF(result.document())) {
            assertThat(signed.getSignatureDictionaries()).hasSize(1);
        }
        verify(renderCertificatePdf).render(any(CertificateContent.class));
        verify(repository).save(result);
        verify(journal).append(any(), any());
    }

    @Test
    void issue_for_unregistered_status_throws() {
        when(findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of());
        when(findRegistryRecord.findByStatus(RegistrationStatus.DEREGISTERED)).thenReturn(List.of());

        assertThatThrownBy(() -> service.issue("РИ-2026-000099", ACTOR)).isInstanceOf(DomainException.class);
        verify(journal, never()).append(any(), any());
    }

    @Test
    void issue_from_record_for_unregistered_status_throws() {
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 4);
        RegistryRecord record = naturalPersonRecord(number, RegistrationStatus.UNDER_REVIEW);

        assertThatThrownBy(() -> service.issue(record, ACTOR)).isInstanceOf(DomainException.class);
        verify(journal, never()).append(any(), any());
        verifyNoInteractions(findRegistryRecord);
    }

    @Test
    void verify_returns_previously_issued_certificate() {
        UUID code = UUID.randomUUID();
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 5);
        RegistryRecord record = naturalPersonRecord(number, RegistrationStatus.REGISTERED);
        CertificateOfRegistration existing = new CertificateOfRegistration(code, java.time.Instant.now(),
                PublicPortalService.toPublicEntry(record), record.id(), new byte[]{1});
        when(repository.findByVerificationCode(code)).thenReturn(Optional.of(existing));

        assertThat(service.verify(code)).contains(existing);
    }

    private static RegistryRecord naturalPersonRecord(RegistrationNumber number, RegistrationStatus status) {
        Person person = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        Particulars particulars = new NaturalPersonParticulars(person, "ivan@example.bg", "+359888000000", Optional.empty());
        List<String> policyAreas = List.of("09");
        List<String> areaOfInterest = List.of("1400");
        List<DraftActReference> draftActs =
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п"));
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                particulars, null, policyAreas, areaOfInterest, draftActs, status, number, null, null, null);
    }
}
