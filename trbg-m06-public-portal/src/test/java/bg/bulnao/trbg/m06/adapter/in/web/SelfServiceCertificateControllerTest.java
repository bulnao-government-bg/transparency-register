package bg.bulnao.trbg.m06.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m06.domain.CertificateOfRegistration;
import bg.bulnao.trbg.m06.domain.PublicRegistryEntry;
import bg.bulnao.trbg.m06.port.in.IssueCertificate;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class SelfServiceCertificateControllerTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    @Test
    void requireAccess_passes_when_account_matches() {
        UUID accountId = UUID.randomUUID();
        RegistryRecord record = naturalPersonRecord(accountId, RegistrationNumber.generate(2026, "0500", 1, 1),
                RegistrationStatus.REGISTERED);
        SelfServiceCertificateController.requireAccess(record, accountId, "irrelevant");
    }

    @Test
    void requireAccess_throws_when_account_and_identity_do_not_match() {
        RegistryRecord record = naturalPersonRecord(UUID.randomUUID(), RegistrationNumber.generate(2026, "0500", 1, 1),
                RegistrationStatus.REGISTERED);
        assertThatThrownBy(() -> SelfServiceCertificateController.requireAccess(record, UUID.randomUUID(), "0000000000"))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void requireAccess_throws_when_record_has_no_owner_and_identity_does_not_match() {
        RegistryRecord record = naturalPersonRecord(null, RegistrationNumber.generate(2026, "0500", 1, 1),
                RegistrationStatus.REGISTERED);
        assertThatThrownBy(() -> SelfServiceCertificateController.requireAccess(record, UUID.randomUUID(), "0000000000"))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void certificateFor_issues_when_owner_matches() {
        UUID accountId = UUID.randomUUID();
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 1);
        RegistryRecord record = naturalPersonRecord(accountId, number, RegistrationStatus.REGISTERED);

        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));

        IssueCertificate issueCertificate = mock(IssueCertificate.class);
        PublicRegistryEntry snapshot = new PublicRegistryEntry(
                number.value(), EntryType.NATURAL_PERSON, RegistrationStatus.REGISTERED,
                "Иван Иванов", List.of(), null, List.of("09"), List.of("1400"), false, null, null, null, List.of());
        CertificateOfRegistration certificate = new CertificateOfRegistration(
                UUID.randomUUID(), Instant.now(), snapshot, record.id(), new byte[]{1, 2, 3});
        when(issueCertificate.issue(record, ACTOR)).thenReturn(certificate);

        SelfServiceCertificateController controller =
                new SelfServiceCertificateController(findRegistryRecord, issueCertificate);

        var response = controller.certificateFor(record.id().toString(), accountId, "irrelevant", ACTOR);

        assertThat(response.verificationCode()).isEqualTo(certificate.verificationCode().toString());
        verify(issueCertificate).issue(record, ACTOR);
    }

    @Test
    void downloadCertificatePdf_returns_document_with_attachment_headers() {
        UUID accountId = UUID.randomUUID();
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 1);
        RegistryRecord record = naturalPersonRecord(accountId, number, RegistrationStatus.REGISTERED);

        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));

        IssueCertificate issueCertificate = mock(IssueCertificate.class);
        PublicRegistryEntry snapshot = new PublicRegistryEntry(
                number.value(), EntryType.NATURAL_PERSON, RegistrationStatus.REGISTERED,
                "Иван Иванов", List.of(), null, List.of("09"), List.of("1400"), false, null, null, null, List.of());
        byte[] pdfBytes = {1, 2, 3, 4};
        CertificateOfRegistration certificate =
                new CertificateOfRegistration(UUID.randomUUID(), Instant.now(), snapshot, record.id(), pdfBytes);
        when(issueCertificate.issue(record, ACTOR)).thenReturn(certificate);

        SelfServiceCertificateController controller =
                new SelfServiceCertificateController(findRegistryRecord, issueCertificate);

        var response = controller.certificatePdfFor(record.id().toString(), accountId, "irrelevant", ACTOR);

        assertThat(response.getBody()).isEqualTo(pdfBytes);
        assertThat(response.getHeaders().getFirst("Content-Disposition"))
                .isEqualTo("attachment; filename=\"udostoverenie-" + number.value() + ".pdf\"");
    }

    @Test
    void certificateFor_throws_when_record_not_found() {
        UUID id = UUID.randomUUID();
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        when(findRegistryRecord.findById(RegistryIdentifier.of(id.toString()))).thenReturn(Optional.empty());
        IssueCertificate issueCertificate = mock(IssueCertificate.class);

        SelfServiceCertificateController controller =
                new SelfServiceCertificateController(findRegistryRecord, issueCertificate);

        assertThatThrownBy(() -> controller.certificateFor(id.toString(), UUID.randomUUID(), "irrelevant", ACTOR))
                .isInstanceOf(DomainException.class);
        verifyNoInteractions(issueCertificate);
    }

    @Test
    void certificateFor_throws_when_account_and_identity_do_not_match_record() {
        UUID ownerAccountId = UUID.randomUUID();
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 1);
        RegistryRecord record = naturalPersonRecord(ownerAccountId, number, RegistrationStatus.REGISTERED);

        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));
        IssueCertificate issueCertificate = mock(IssueCertificate.class);

        SelfServiceCertificateController controller =
                new SelfServiceCertificateController(findRegistryRecord, issueCertificate);

        assertThatThrownBy(() -> controller.certificateFor(record.id().toString(), UUID.randomUUID(), "0000000000", ACTOR))
                .isInstanceOf(DomainException.class);
        verifyNoInteractions(issueCertificate);
    }

    @Test
    void certificateFor_throws_when_record_has_no_registration_number_yet() {
        UUID accountId = UUID.randomUUID();
        RegistryRecord record = naturalPersonRecord(accountId, null, RegistrationStatus.UNDER_REVIEW);

        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));
        IssueCertificate issueCertificate = mock(IssueCertificate.class);

        SelfServiceCertificateController controller =
                new SelfServiceCertificateController(findRegistryRecord, issueCertificate);

        assertThatThrownBy(() -> controller.certificateFor(record.id().toString(), accountId, "irrelevant", ACTOR))
                .isInstanceOf(DomainException.class);
        verifyNoInteractions(issueCertificate);
    }

    private static RegistryRecord naturalPersonRecord(UUID accountId, RegistrationNumber number, RegistrationStatus status) {
        Person person = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        Particulars particulars = new NaturalPersonParticulars(person, "ivan@example.bg", "+359888000000", Optional.empty());
        List<String> policyAreas = List.of("09");
        List<String> areaOfInterest = List.of("1400");
        List<DraftActReference> draftActs =
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п"));
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON, particulars, null,
                policyAreas, areaOfInterest, draftActs, status, number, null, accountId, null);
    }
}
