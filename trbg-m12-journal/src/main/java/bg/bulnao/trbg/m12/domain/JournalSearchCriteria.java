package bg.bulnao.trbg.m12.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;

/**
 * Филтри за междуагрегатно търсене в журнала (административен екран, чл. 12, ал. 9
 * НОИИСРЕАУ — достъпът до данните минава единствено през журналиращия слой). Всяко поле
 * е по избор — {@code null} означава "без филтър по това поле".
 */
public record JournalSearchCriteria(
        RegistryIdentifier aggregateId,
        String eventType,
        String actorIdentifier,
        Instant from,
        Instant to,
        int page,
        int size
) {
    public JournalSearchCriteria {
        if (page < 0) {
            throw new IllegalArgumentException("page не може да е отрицателен");
        }
        if (size < 1 || size > 200) {
            throw new IllegalArgumentException("size трябва да е между 1 и 200");
        }
    }
}
