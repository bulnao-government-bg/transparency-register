package bg.bulnao.trbg.m02.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m08.domain.SignatureFormat;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Декларация по образеца от приложението към чл. 5, ал. 7 от Наредба № Н-1
 * (опростен състав: имена, ЕГН/ЛНЧ/дата на раждане, качество на деклариращия),
 * подписана с квалифициран електронен подпис и подадена по електронен път.
 *
 * <p>Резултатът от валидацията на подписа ({@link #validationResult}) се
 * съхранява като част от декларацията — включително при невалиден подпис,
 * за доказателствени цели (чл. 12 НОИИСРЕАУ: журналира се всеки опит).
 *
 * <p>{@code authorizationDocument} (пълномощно, PDF) се пренася само за
 * {@link DeclarantCapacity#AUTHORIZED_PERSON} — когато деклариращият не е
 * идентифициран пряко нито като самото лице, нито като законен представител на
 * ЮЛ (виж {@code DeclarationController} javadoc за автоматичното определяне на
 * capacity спрямо eAuth сесията на подателя).
 *
 * <p>{@code document} (самата подписана декларация, PDF) се пренася по същия начин
 * и само за {@link DeclarantCapacity#AUTHORIZED_PERSON} (self-sign декларациите нямат
 * прикачен файл — самоличността е потвърдена чрез eAuth сесията) — съхранена, за да може
 * длъжностното лице да я прегледа в работния списък (виж {@code DeclarationController}).
 */
public record Declaration(
        RegistryIdentifier id,
        RegistryIdentifier registryRecordId,
        String declarantFullName,
        String declarantNationalId,
        DeclarantCapacity capacity,
        SignatureFormat signatureFormat,
        SignatureValidationResult validationResult,
        Instant submittedAt,
        Optional<byte[]> authorizationDocument,
        Optional<byte[]> document,
        List<DeclarationSignature> signatures,
        List<DeclarationAttachment> attachments
) {

    public Declaration {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(registryRecordId, "registryRecordId");
        Objects.requireNonNull(declarantFullName, "declarantFullName");
        Objects.requireNonNull(declarantNationalId, "declarantNationalId");
        Objects.requireNonNull(capacity, "capacity");
        Objects.requireNonNull(signatureFormat, "signatureFormat");
        Objects.requireNonNull(validationResult, "validationResult");
        Objects.requireNonNull(submittedAt, "submittedAt");
        authorizationDocument = authorizationDocument == null ? Optional.empty() : authorizationDocument;
        document = document == null ? Optional.empty() : document;
        signatures = signatures == null ? List.of() : List.copyOf(signatures);
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }

    /** Приета е, когато всички подписи са валидни. Стар ред без подписи (преди V46) се
     * решава по {@link #validationResult}, както досега. */
    public boolean isAccepted() {
        return signatures.isEmpty() ? validationResult.valid()
                : signatures.stream().allMatch(s -> s.validationResult().valid());
    }
}
