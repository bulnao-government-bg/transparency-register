package bg.bulnao.trbg.m12.port.in;

import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m12.domain.JournalRecord;

/**
 * Входен порт (use case) на М12: единственият легитимен начин да се създаде
 * журнален запис. Останалите модули не пишат директно в хранилището на журнала —
 * викат тази операция и получават обратно създадения {@link JournalRecord}
 * (с генерирания хеш и времеви печат), за да го обвържат със собствената си проекция.
 */
public interface AppendJournalEntry {

    /**
     * @param event       домейн събитието, което се журналира
     * @param payloadJson пълното състояние на обстоятелствата към момента на събитието
     *                    (сериализирано JSON, чл. 12, ал. 3 НОИИСРЕАУ)
     */
    JournalRecord append(DomainEvent event, String payloadJson);

    /**
     * Заключва веригата на агрегата до края на текущата транзакция (извиква се само в такава).
     * {@link #append} го прави сам; отделно извикване е нужно, когато проверка "чети, после пиши"
     * по същия агрегат трябва да е атомарна. Повторното заключване в същата транзакция е безвредно.
     */
    void lockChain(RegistryIdentifier aggregateId);
}
