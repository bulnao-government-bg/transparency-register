package bg.bulnao.trbg.m02.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m02.domain.DeregistrationRequest;
import bg.bulnao.trbg.m02.port.out.DeregistrationRequestRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Работата на длъжностното лице по чл. 3 от Наредбата със заявленията за заличаване (М03). */
public interface ReviewDeregistrationRequests {

    List<QueueItem> listOpen();

    void approve(RegistryIdentifier requestId, Actor actor);

    void requestCorrections(RegistryIdentifier requestId, String instructions, Actor actor);

    List<DeregistrationRequestRepository.Document> documents(RegistryIdentifier requestId);

    Optional<byte[]> download(RegistryIdentifier requestId, String documentId);

    /** Нощната задача на М03: изтекли указания → заявлението отпада; напомняне 1–2 дни преди срока;
     * просрочено от длъжностното лице → ескалация (веднъж). */
    /** {@code sendReminders} — само нощната задача; ръчният бутон не праща напомняния повторно. */
    DeadlineResult enforceDeadlines(Actor actor, boolean sendReminders);

    record QueueItem(String requestId, String registryRecordId, String registrationNumber, String name,
                     DeregistrationRequest.Status status, Instant statusSince, Instant deadline, boolean overdue,
                     String capacity, String reviewNote) {
    }

    record DeadlineResult(int expired, int reminded, int escalated) {
    }
}
