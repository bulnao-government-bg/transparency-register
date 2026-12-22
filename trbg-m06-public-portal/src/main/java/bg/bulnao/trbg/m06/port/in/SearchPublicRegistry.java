package bg.bulnao.trbg.m06.port.in;

import bg.bulnao.trbg.m06.domain.PublicRegistryEntry;
import bg.bulnao.trbg.m06.domain.PublicRegistryHistoryEntry;

import java.util.List;
import java.util.Optional;

/**
 * Публично търсене по критериите на чл. 18, ал. 1 ЗППИ. Обхваща само партиди
 * в REGISTERED или DEREGISTERED статус — незавършените заявявания (SUBMITTED,
 * UNDER_REVIEW, CORRECTIONS_REQUESTED) не са публични.
 */
public interface SearchPublicRegistry {

    Optional<PublicRegistryEntry> findByRegistrationNumber(String registrationNumber);

    /** Търсене по ЕГН/ЛНЧ — връща съвпадение, без да разкрива стойността (чл. 20 ЗППИ). */
    Optional<PublicRegistryEntry> findByNationalId(String nationalId);

    List<PublicRegistryEntry> findByRegistrationCode(String registrationCode);

    /** Частично съвпадение по имена/наименование. */
    List<PublicRegistryEntry> searchByName(String query);

    List<PublicRegistryEntry> findByPolicyAreaCode(String code);

    List<PublicRegistryEntry> findByAreaOfInterestCode(String code);

    /** Разширено търсене — всички зададени критерии се комбинират с И (виж {@link RegistrySearchCriteria}). */
    List<PublicRegistryEntry> search(RegistrySearchCriteria criteria);

    /** Пълният списък на публично видимите партиди — за обемно/машинночетимо предоставяне (М07). */
    List<PublicRegistryEntry> findAll();

    /** История на вписванията/заличаванията — само вид на събитие + момент, без payload (чл. 20 ЗППИ). */
    List<PublicRegistryHistoryEntry> history(String registrationNumber);
}
