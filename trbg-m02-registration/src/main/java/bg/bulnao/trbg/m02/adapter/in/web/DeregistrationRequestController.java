package bg.bulnao.trbg.m02.adapter.in.web;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import bg.bulnao.trbg.m02.port.in.ManageDeregistrationRequest;
import bg.bulnao.trbg.m02.port.in.SubmitDeclaration;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

/**
 * Програмен интерфейс за заявление за заличаване на вписването по чл. 16, ал. 1 ЗППИ
 * (чл. 52б, ал. 1, т. 4 ЗЕУ) — същият, който ползва и публичният фронтенд. Поток и решения:
 * docs/deregistration.md. Качеството на заявителя се определя сървърно, както при вписване
 * ({@link DeclarationController#detectCapacity}).
 */
@RestController
@RequestMapping("/api/v1/registry-records/{registryRecordId}/deregistration-request")
class DeregistrationRequestController {

    private final ManageDeregistrationRequest manage;
    private final FindRegistryRecord findRegistryRecord;

    DeregistrationRequestController(ManageDeregistrationRequest manage, FindRegistryRecord findRegistryRecord) {
        this.manage = manage;
        this.findRegistryRecord = findRegistryRecord;
    }

    /** Допустимост (П1/П2), текущо заявление, подписващи, други активни партиди на лицето. */
    @GetMapping
    ManageDeregistrationRequest.Overview overview(@PathVariable String registryRecordId) {
        return manage.overview(RegistryIdentifier.of(registryRecordId), CurrentActor.currentAccountId(),
                CurrentActor.currentPersonIdentifier());
    }

    @PostMapping
    ManageDeregistrationRequest.Overview start(@PathVariable String registryRecordId) {
        return manage.start(RegistryIdentifier.of(registryRecordId), CurrentActor.currentAccountId(),
                CurrentActor.currentPersonIdentifier(), CurrentActor.require());
    }

    @PostMapping("/preview")
    ResponseEntity<byte[]> preview(@PathVariable String registryRecordId, @RequestBody DeclarationController.PreviewRequest request) {
        byte[] pdf = manage.preview(RegistryIdentifier.of(registryRecordId), CurrentActor.currentAccountId(),
                CurrentActor.currentPersonIdentifier(), request.signer());
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"zaiavlenie-zalichavane.pdf\"")
                .body(pdf);
    }

    @PostMapping("/submit")
    SubmitResponse submit(@PathVariable String registryRecordId,
                          @RequestBody DeclarationController.SubmitDeclarationRequest request) {
        RegistryIdentifier recordId = RegistryIdentifier.of(registryRecordId);
        RegistryRecord record = findRegistryRecord.findById(recordId)
                .orElseThrow(() -> new DomainException("Няма партида с идентификатор " + recordId));
        DeclarantCapacity capacity = DeclarationController.detectCapacity(record, CurrentActor.currentPersonIdentifier());
        if (request.declarations() == null || request.declarations().stream().anyMatch(java.util.Objects::isNull)
                || (request.attachments() != null && request.attachments().contains(null))) {
            throw new DomainException("Невалидна заявка");
        }
        List<SubmitDeclaration.SignedDeclaration> declarations = request.declarations().stream()
                .map(d -> new SubmitDeclaration.SignedDeclaration(d.signerIdentifier(),
                        DeclarationController.decode(d.documentBase64())))
                .toList();
        List<SubmitDeclaration.Attachment> attachments = request.attachments() == null ? List.of()
                : request.attachments().stream()
                        .map(a -> new SubmitDeclaration.Attachment(
                                Optional.ofNullable(a.description()).filter(x -> !x.isBlank()),
                                DeclarationController.decode(a.documentBase64())))
                        .toList();
        Optional<byte[]> authorization = Optional.ofNullable(request.authorizationDocumentBase64())
                .map(DeclarationController::decode);
        var status = manage.submit(recordId, CurrentActor.currentAccountId(), CurrentActor.currentPersonIdentifier(),
                capacity, declarations, authorization, attachments, CurrentActor.require());
        return new SubmitResponse(status.name());
    }

    @PostMapping("/withdraw")
    ResponseEntity<Void> withdraw(@PathVariable String registryRecordId) {
        manage.withdraw(RegistryIdentifier.of(registryRecordId), CurrentActor.currentAccountId(),
                CurrentActor.currentPersonIdentifier(), CurrentActor.require());
        return ResponseEntity.noContent().build();
    }

    /** status: "COMPLETED" (заличено) | "UNDER_REVIEW" (при длъжностно лице). */
    record SubmitResponse(String status) {
    }
}
