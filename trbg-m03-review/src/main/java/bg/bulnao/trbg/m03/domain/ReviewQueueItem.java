package bg.bulnao.trbg.m03.domain;

import bg.bulnao.trbg.kernel.LegalDeadline;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.EntryType;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;

import java.time.Instant;

/**
 * Проекция за нуждите на работния списък на длъжностното лице (чл. 3 от Наредбата):
 * една партида, чакаща действие в М03, заедно с изчисления 7-дневен срок.
 *
 * <p>{@code statusSince} се извежда от последното съответно събитие в журнала на
 * М12 ({@code RegistrationUnderReview} или {@code CorrectionsRequested}), не от
 * отделно поле в проекцията на М01 — журналът е единственият източник на истина
 * за "откога партидата е в текущия си статус" (чл. 12, ал. 9 НОИИСРЕАУ).
 */
public record ReviewQueueItem(RegistryIdentifier registryRecordId, EntryType entryType, String name,
                               RegistrationStatus status, Instant statusSince, Instant deadline) {

    public static ReviewQueueItem of(RegistryIdentifier id, EntryType entryType, String name,
                                      RegistrationStatus status, Instant statusSince) {
        return new ReviewQueueItem(id, entryType, name, status, statusSince, LegalDeadline.endOf(statusSince, LegalDeadline.REVIEW_DAYS));
    }

    public boolean isOverdue(Instant now) {
        return now.isAfter(deadline);
    }
}
