package bg.bulnao.trbg.m02.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import bg.bulnao.trbg.m02.domain.DeregistrationRequest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Самообслужване по заявление за заличаване (чл. 16, ал. 1 ЗППИ) — виж docs/deregistration.md.
 * Достъпът до партидата се проверява тук ({@code RegistryRecord#isAccessibleBy}).
 */
public interface ManageDeregistrationRequest {

    Overview overview(RegistryIdentifier registryRecordId, UUID accountId, String personIdentifier);

    /** Започва заявление (ЮЛ — след актуализация на представителите от ТР); П1/П2 трябва да са изпълнени. */
    Overview start(RegistryIdentifier registryRecordId, UUID accountId, String personIdentifier, Actor actor);

    /** Запечатаният PDF за подписване от {@code signerIdentifier}. */
    byte[] preview(RegistryIdentifier registryRecordId, UUID accountId, String personIdentifier, String signerIdentifier);

    DeregistrationRequest.Status submit(RegistryIdentifier registryRecordId, UUID accountId, String personIdentifier,
                                        DeclarantCapacity capacity, List<SubmitDeclaration.SignedDeclaration> declarations,
                                        Optional<byte[]> authorizationDocument,
                                        List<SubmitDeclaration.Attachment> attachments, Actor actor);

    void withdraw(RegistryIdentifier registryRecordId, UUID accountId, String personIdentifier, Actor actor);

    /** {@code problems} — защо не може да се заяви сега (П1/П2); {@code earliestDate} — най-ранната
     * дата, на която П2 ще е изпълнена (ако причината е само срокът). */
    record Eligibility(boolean eligible, List<String> problems, Optional<LocalDate> earliestDate) {
    }

    record RequestView(String id, DeregistrationRequest.Status status, Instant statusSince, Optional<Instant> deadline,
                       Optional<String> instructions) {
    }

    record Signer(String identifier, String identifierType, String fullName) {
    }

    record Overview(Eligibility eligibility, Optional<RequestView> request, List<Signer> signers,
                    List<String> otherActiveRegistrationNumbers) {
    }
}
