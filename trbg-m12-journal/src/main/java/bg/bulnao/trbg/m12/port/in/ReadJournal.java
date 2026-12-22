package bg.bulnao.trbg.m12.port.in;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m12.domain.JournalRecord;

import java.time.Instant;
import java.util.List;

/**
 * Входен порт за четене на журнала. По чл. 12, ал. 9 НОИИСРЕАУ достъпът до данните
 * минава единствено през журналиращия слой — т.е. дори самото извличане на данни
 * минава (и се журналира) през тази операция, не директно през проекциите.
 */
public interface ReadJournal {

    /** Пълната верига от журнални записи за даден агрегат, в хронологичен ред. */
    List<JournalRecord> readChain(RegistryIdentifier aggregateId);

    /** Проверка на целостта на веригата за агрегата (периодична/при поискване). */
    boolean verifyIntegrity(RegistryIdentifier aggregateId);

    /**
     * Междуагрегатна справка за даден период — основата на статистиките на М13
     * (чл. 19, ал. 2 ЗППИ: годишен доклад на председателя на СП). Не е за
     * ползване от оперативните модули (М01-М10), само от отчетни/административни.
     */
    List<JournalRecord> findByEventTypesAndOccurredAtBetween(List<String> eventTypes, Instant from, Instant to);
}
