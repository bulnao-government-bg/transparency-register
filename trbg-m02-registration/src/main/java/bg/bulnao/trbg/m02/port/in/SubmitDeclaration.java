package bg.bulnao.trbg.m02.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistrationNumber;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Подаване на декларациите по чл. 5, ал. 7 от Наредбата за вече заявена
 * партида (М01.SubmitRegistration трябва да е извикан преди това).
 *
 * <p>Всеки подписващ (ФЛ — самото лице; ЮЛ — представляващите) има собствена запечатана
 * декларация; подателят качва една или повече подписани с КЕП ({@link SignedDeclaration}).
 * Всяка се проверява срещу печата и ЕГН/ЛНЧ на своя подписващ. Достатъчността на подписите
 * по начина на представляване решава {@code SigningRequirement}. Изходът при валидни подписи:
 * <ul>
 *   <li>достатъчни подписи при {@link DeclarantCapacity#SELF} /
 *       {@link DeclarantCapacity#LEGAL_REPRESENTATIVE} — незабавно вписване (чл. 6, ал. 3);</li>
 *   <li>{@link DeclarantCapacity#AUTHORIZED_PERSON}, коригирана декларация или начин на
 *       представляване, изискващ преценка — "в процес на проверка" (чл. 7).</li>
 * </ul>
 * {@code declarantFullName/declarantNationalId} са само за записа в декларацията.
 * {@code authorizationDocument} е непразен само за AUTHORIZED_PERSON; {@code attachments} са
 * допълнителни PDF документи и не влияят на изхода. {@code accountId} е акаунтът на подателя (за RegiX).
 */
public interface SubmitDeclaration {

    Outcome submit(RegistryIdentifier registryRecordId, DeclarantCapacity capacity,
                    String declarantFullName, String declarantNationalId,
                    List<SignedDeclaration> declarations, Optional<byte[]> authorizationDocument,
                    List<Attachment> attachments, UUID accountId, Actor actor);

    record SignedDeclaration(String signerIdentifier, byte[] document) {
    }

    record Attachment(Optional<String> description, byte[] document) {
    }

    enum Status {
        REGISTERED,
        UNDER_REVIEW,
        REJECTED
    }

    /** {@code reviewReason}: защо партидата е в проверка — показва се на заявителя (бележка А6 на БЦНП). */
    record Outcome(Status status, Optional<RegistrationNumber> registrationNumber, Optional<String> failureReason,
                   Optional<String> reviewReason) {

        public static Outcome registered(RegistrationNumber number) {
            return new Outcome(Status.REGISTERED, Optional.of(number), Optional.empty(), Optional.empty());
        }

        public static Outcome underReview(String reason) {
            return new Outcome(Status.UNDER_REVIEW, Optional.empty(), Optional.empty(), Optional.of(reason));
        }

        public static Outcome rejected(String reason) {
            return new Outcome(Status.REJECTED, Optional.empty(), Optional.of(reason), Optional.empty());
        }
    }
}
