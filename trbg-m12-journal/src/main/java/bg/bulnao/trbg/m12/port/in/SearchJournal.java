package bg.bulnao.trbg.m12.port.in;

import bg.bulnao.trbg.m12.domain.JournalSearchCriteria;
import bg.bulnao.trbg.m12.domain.JournalSearchPage;

import java.util.List;

/**
 * Междуагрегатно търсене в журнала за административния екран ("Одитен журнал",
 * back-office, ADMINISTRATOR-only — виж SecurityConfig). За разлика от
 * {@link ReadJournal#readChain}, който чете веригата на ЕДИН агрегат, тук се търси
 * по филтри (агрегат/вид събитие/извършител/период) с пагинация през целия журнал.
 */
public interface SearchJournal {

    JournalSearchPage search(JournalSearchCriteria criteria);

    /** Различните {@code eventType} стойности, срещани в журнала — за филтър-падащо меню. */
    List<String> listEventTypes();
}
