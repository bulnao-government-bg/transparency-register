package bg.bulnao.trbg.m02.adapter.in.web;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.LegalEntityParticulars;
import bg.bulnao.trbg.m01.domain.NaturalPersonParticulars;
import bg.bulnao.trbg.m01.domain.Person;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import bg.bulnao.trbg.m02.port.in.GenerateDeclarationPreview;
import bg.bulnao.trbg.m02.port.in.GetSigningRequirement;
import bg.bulnao.trbg.m02.port.in.ListDeclarationDocuments;
import bg.bulnao.trbg.m02.port.in.SubmitDeclaration;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * REST адаптер за М02. Извършителят идва от Spring Security контекста
 * ({@link CurrentActor}) — виж SecurityConfig в trbg-app за ролевите правила.
 * document (PDF с вграден PAdES подпис) се пренася като base64 в JSON тялото
 * (опростяване за скелета; реалният канал за подаване на многосъставни
 * документи се фиксира в техническото задание).
 *
 * <p><b>Качеството на деклариращия ({@code capacity}) се определя ИЗЦЯЛО тук,
 * сървърно</b> — НЕ идва от клиента (виж стария коментар над отпадналото поле
 * {@code capacity} в заявката): клиентски избираемо поле би позволило на
 * подател да заяви "Лично"/"Законен представител" без реално основание.
 * Сравняваме ЕГН/ЛНЧ на текущата eAuth сесия ({@link TrbgUserDetails#getUsername()},
 * равно на {@code personIdentifier} — виж {@code UserAccount} javadoc) срещу
 * партидата:
 * <ul>
 *   <li>ФЛ партида, {@code identifier} == сесията → {@link DeclarantCapacity#SELF}.</li>
 *   <li>ЮЛ партида, някой от {@code representatives[].identifier} == сесията →
 *       {@link DeclarantCapacity#LEGAL_REPRESENTATIVE}.</li>
 *   <li>Иначе → {@link DeclarantCapacity#AUTHORIZED_PERSON}.</li>
 * </ul>
 * Подаването носи по една подписана с КЕП декларация за всеки подписващ
 * ({@code declarations[].signerIdentifier}) и по избор допълнителни PDF документи; за
 * AUTHORIZED_PERSON е задължително и пълномощно ({@code authorizationDocumentBase64}).
 * Името/идентификаторът на деклариращия в записа се извеждат от партидата (ЮЛ — фирма/ЕИК,
 * ФЛ — самото лице).
 */
@RestController
@RequestMapping("/api/v1/registry-records/{registryRecordId}/declaration")
class DeclarationController {

    private final SubmitDeclaration submitDeclaration;
    private final FindRegistryRecord findRegistryRecord;
    private final ListDeclarationDocuments listDeclarationDocuments;
    private final GenerateDeclarationPreview generateDeclarationPreview;
    private final GetSigningRequirement getSigningRequirement;

    DeclarationController(SubmitDeclaration submitDeclaration, FindRegistryRecord findRegistryRecord,
                           ListDeclarationDocuments listDeclarationDocuments,
                           GenerateDeclarationPreview generateDeclarationPreview,
                           GetSigningRequirement getSigningRequirement) {
        this.submitDeclaration = submitDeclaration;
        this.findRegistryRecord = findRegistryRecord;
        this.listDeclarationDocuments = listDeclarationDocuments;
        this.generateDeclarationPreview = generateDeclarationPreview;
        this.getSigningRequirement = getSigningRequirement;
    }

    /** Предварителен преглед — обобщение на стъпка 1 + примерен текст на декларацията,
     * с реален PAdES подпис (self-signed сертификат на системата — виж {@code DeclarationPreviewService}). Достъпен за
     * акаунта, подал стъпка 1, ИЛИ за потребител със самоличностно съвпадение — виж
     * {@link RegistryRecord#isAccessibleBy}. */
    @PostMapping("/preview")
    ResponseEntity<byte[]> preview(@PathVariable String registryRecordId, @RequestBody PreviewRequest request) {
        byte[] pdf = generateDeclarationPreview.generate(
                RegistryIdentifier.of(registryRecordId), CurrentActor.currentAccountId(),
                CurrentActor.currentPersonIdentifier(), request.signer());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"declaracia-preview.pdf\"")
                .body(pdf);
    }

    /** Кой може да подпише и какво е изискването за подписите — същият достъп като при прегледа. */
    @GetMapping("/requirement")
    GetSigningRequirement.Requirement requirement(@PathVariable String registryRecordId) {
        return getSigningRequirement.get(RegistryIdentifier.of(registryRecordId),
                CurrentActor.currentAccountId(), CurrentActor.currentPersonIdentifier(), CurrentActor.require());
    }

    /** Документите на последното прието подаване — само за вътрешните роли (AUDIT_OFFICE_OFFICIAL/
     * ADMINISTRATOR), виж SecurityConfig в trbg-app; длъжностното лице ги преглежда преди
     * Одобри/Заличи в работния списък. */
    @GetMapping("/documents")
    List<DocumentDto> documents(@PathVariable String registryRecordId) {
        return listDeclarationDocuments.list(RegistryIdentifier.of(registryRecordId)).stream()
                .map(d -> new DocumentDto(d.id(), d.kind().name(), d.label()))
                .toList();
    }

    @GetMapping("/documents/{documentId}")
    ResponseEntity<byte[]> document(@PathVariable String registryRecordId, @PathVariable String documentId) {
        return listDeclarationDocuments.download(RegistryIdentifier.of(registryRecordId), documentId)
                .map(bytes -> ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_PDF)
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"document.pdf\"")
                        .body(bytes))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    ResponseEntity<DeclarationResponse> submit(@PathVariable String registryRecordId,
                                                @RequestBody SubmitDeclarationRequest request) {
        RegistryIdentifier recordId = RegistryIdentifier.of(registryRecordId);
        RegistryRecord record = findRegistryRecord.findById(recordId)
                .orElseThrow(() -> new DomainException("Няма партида с идентификатор " + recordId));
        // Същият достъп като при прегледа — преди каквито и да е справки, съобщения с имена и записи.
        if (!record.isAccessibleBy(CurrentActor.currentAccountId(), CurrentActor.currentPersonIdentifier())) {
            throw new DomainException("Нямате права върху тази партида.");
        }

        DeclarantCapacity capacity = detectCapacity(record, CurrentActor.currentPersonIdentifier());

        if (request.declarations() == null || request.declarations().isEmpty()) {
            throw new DomainException("Прикачете поне една подписана декларация.");
        }
        if (request.declarations().contains(null)
                || (request.attachments() != null && request.attachments().contains(null))) {
            throw new DomainException("Невалидна заявка");
        }
        List<SubmitDeclaration.SignedDeclaration> declarations = request.declarations().stream()
                .map(d -> new SubmitDeclaration.SignedDeclaration(d.signerIdentifier(), decode(d.documentBase64())))
                .toList();
        List<SubmitDeclaration.Attachment> attachments = request.attachments() == null ? List.of()
                : request.attachments().stream()
                        .map(a -> new SubmitDeclaration.Attachment(
                                Optional.ofNullable(a.description()).filter(x -> !x.isBlank()), decode(a.documentBase64())))
                        .toList();

        Optional<byte[]> authorizationDocument = Optional.empty();
        if (capacity == DeclarantCapacity.AUTHORIZED_PERSON) {
            if (request.authorizationDocumentBase64() == null) {
                throw new DomainException(
                        "Деклариращият не е самото лице/законен представител — прикачете подписаните "
                                + "декларации и пълномощно.");
            }
            authorizationDocument = Optional.of(decode(request.authorizationDocumentBase64()));
        }

        // Името/идентификаторът в записа идват от партидата, не от клиента.
        String declarantFullName;
        String declarantNationalId;
        if (record.particulars() instanceof LegalEntityParticulars lp) {
            declarantFullName = lp.identity().companyName();
            declarantNationalId = lp.identity().identifier();
        } else {
            Person person = ((NaturalPersonParticulars) record.particulars()).person();
            declarantFullName = person.fullName();
            declarantNationalId = person.identifier();
        }

        SubmitDeclaration.Outcome outcome = submitDeclaration.submit(
                recordId, capacity, declarantFullName, declarantNationalId,
                declarations, authorizationDocument, attachments, CurrentActor.currentAccountId(),
                CurrentActor.require());
        return ResponseEntity.ok(toResponse(outcome));
    }

    static byte[] decode(String base64) {
        if (base64 == null) {
            throw new DomainException("Липсва съдържание на документ.");
        }
        try {
            return Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new DomainException("Невалидно съдържание на документ.");
        }
    }

    // TODO: тук съвпадението е само по стойност (identifier), без тип (identifierType) —
    // за разлика от RegistryRecord#isAccessibleBy, който пази достъпа по-горе. Равняването на
    // двете логики за съвпадение е естествено за бъдещия §4 sync-job проект.
    /** SELF/LEGAL_REPRESENTATIVE при съвпадение на ЕГН/ЛНЧ, иначе AUTHORIZED_PERSON. */
    static DeclarantCapacity detectCapacity(RegistryRecord record, String callerNationalId) {
        if (record.particulars() instanceof NaturalPersonParticulars np
                && Objects.equals(np.person().identifier(), callerNationalId)) {
            return DeclarantCapacity.SELF;
        }
        if (record.particulars() instanceof LegalEntityParticulars lp
                && lp.representatives().stream().map(Person::identifier)
                        .anyMatch(identifier -> Objects.equals(identifier, callerNationalId))) {
            return DeclarantCapacity.LEGAL_REPRESENTATIVE;
        }
        return DeclarantCapacity.AUTHORIZED_PERSON;
    }

    private static DeclarationResponse toResponse(SubmitDeclaration.Outcome outcome) {
        return new DeclarationResponse(
                outcome.status().name(),
                outcome.registrationNumber().map(n -> n.value()).orElse(null),
                outcome.failureReason().orElse(null),
                outcome.reviewReason().orElse(null));
    }

    /** {@code capacity} и името/идентификаторът на деклариращия НЕ се приемат от клиента (виж класовия
     * javadoc). {@code authorizationDocumentBase64} — само за AUTHORIZED_PERSON. */
    record SubmitDeclarationRequest(List<SignedDeclarationDto> declarations, String authorizationDocumentBase64,
                                     List<AttachmentDto> attachments) {
    }

    record SignedDeclarationDto(String signerIdentifier, String documentBase64) {
    }

    record DocumentDto(String id, String kind, String label) {
    }

    record AttachmentDto(String description, String documentBase64) {
    }

    /** status: "REGISTERED" | "UNDER_REVIEW" | "REJECTED" (виж {@link SubmitDeclaration.Status}). */
    record DeclarationResponse(String status, String registrationNumber, String failureReason,
                               String reviewReason) {
    }

    /** ЕГН/ЛНЧ на подписващия — в тялото, не в адреса. */
    record PreviewRequest(String signer) {
    }
}
