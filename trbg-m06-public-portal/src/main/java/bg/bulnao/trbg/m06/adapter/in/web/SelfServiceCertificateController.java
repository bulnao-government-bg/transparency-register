package bg.bulnao.trbg.m06.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m06.domain.CertificateOfRegistration;
import bg.bulnao.trbg.m06.domain.PublicRegistryEntry;
import bg.bulnao.trbg.m06.port.in.IssueCertificate;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/**
 * Self-service издаване на удостоверение за собствената (или представлявана) партида —
 * само INTEREST_REPRESENTATIVE (виж SecurityConfig в trbg-app), само за партида, достъпна
 * за текущия потребител ({@link RegistryRecord#isAccessibleBy}: accountId собственост ИЛИ
 * самоличностно съвпадение — виж docs/superpowers/specs/
 * 2026-08-20-identity-based-registry-access-design.md). Заменя предишния анонимен
 * POST /api/v1/public/certificates (PublicPortalController.devActor() TODO вече
 * е разрешен — виж git history за премахнатия ендпойнт). GET
 * /api/v1/public/certificates/{verificationCode} (проверка по код) си остава в
 * PublicPortalController, публична, непроменена.
 */
@RestController
@RequestMapping("/api/v1/registry-records")
class SelfServiceCertificateController {

    private final FindRegistryRecord findRegistryRecord;
    private final IssueCertificate issueCertificate;

    SelfServiceCertificateController(FindRegistryRecord findRegistryRecord, IssueCertificate issueCertificate) {
        this.findRegistryRecord = findRegistryRecord;
        this.issueCertificate = issueCertificate;
    }

    @PostMapping("/{id}/certificate")
    CertificateResponse issueOwnCertificate(@PathVariable String id) {
        return certificateFor(id, CurrentActor.currentAccountId(), CurrentActor.currentPersonIdentifier(),
                CurrentActor.require());
    }

    /** Изтегля удостоверението като PDF (Приложение А дизайн) — издава ново само ако данните
     * на партидата са се променили от последното издаване (виж {@code CertificateService}),
     * иначе преизползва вече генерирания файл. */
    @GetMapping("/{id}/certificate/pdf")
    ResponseEntity<byte[]> downloadCertificatePdf(@PathVariable String id) {
        return certificatePdfFor(id, CurrentActor.currentAccountId(), CurrentActor.currentPersonIdentifier(),
                CurrentActor.require());
    }

    ResponseEntity<byte[]> certificatePdfFor(String id, UUID currentAccountId, String currentPersonIdentifier, Actor actor) {
        RegistryRecord record = findRegistryRecord.findById(RegistryIdentifier.of(id))
                .orElseThrow(() -> new DomainException("Няма партида с идентификатор " + id));
        requireAccess(record, currentAccountId, currentPersonIdentifier);
        record.registrationNumber()
                .orElseThrow(() -> new DomainException("Партидата все още няма регистрационен номер."));
        CertificateOfRegistration certificate = issueCertificate.issue(record, actor);
        String fileName = "udostoverenie-" + certificate.snapshot().registrationNumber() + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(certificate.document());
    }

    CertificateResponse certificateFor(String id, UUID currentAccountId, String currentPersonIdentifier, Actor actor) {
        RegistryRecord record = findRegistryRecord.findById(RegistryIdentifier.of(id))
                .orElseThrow(() -> new DomainException("Няма партида с идентификатор " + id));
        requireAccess(record, currentAccountId, currentPersonIdentifier);
        record.registrationNumber()
                .orElseThrow(() -> new DomainException("Партидата все още няма регистрационен номер."));
        CertificateOfRegistration certificate = issueCertificate.issue(record, actor);
        return CertificateResponse.of(certificate);
    }

    static void requireAccess(RegistryRecord record, UUID currentAccountId, String currentPersonIdentifier) {
        if (!record.isAccessibleBy(currentAccountId, currentPersonIdentifier)) {
            throw new DomainException("Нямате права върху тази партида.");
        }
    }

    record CertificateResponse(String verificationCode, Instant issuedAt, PublicRegistryEntry snapshot) {
        static CertificateResponse of(CertificateOfRegistration c) {
            return new CertificateResponse(c.verificationCode().toString(), c.issuedAt(), c.snapshot());
        }
    }
}
