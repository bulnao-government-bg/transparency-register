package bg.bulnao.trbg.m01.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m01.domain.EntryType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Вписаните представители на интереси, посочили даден орган по чл. 5 ЗППИ като област на
 * интерес. С този списък органът ги информира за подготвяни проекти и ги кани в работни групи
 * и форуми по своите канали (чл. 17, ал. 1, т. 1–2 ЗППИ). Регистърът не изпраща нищо.
 */
public interface FindInstitutionRepresentatives {

    /** Само за преглед на екрана; не се журналира. */
    List<Representative> list(String authorityBodyCode);

    /** CSV (UTF-8 с BOM, разделител „;“) за Excel. Всяко изтегляне се журналира в М12
     * с кода на органа и рег. номерата на изнесените партиди. */
    String exportCsv(String authorityBodyCode, UUID exportedByAccountId, Actor actor);

    /** {@code email} и {@code registeredAt} може да са null. */
    record Representative(String registrationNumber, EntryType entryType, String name, String email,
                          Instant registeredAt) {
    }
}
