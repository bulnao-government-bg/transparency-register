package bg.bulnao.trbg.m09.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;

import java.util.List;

/**
 * Насрещна проверка на статуса на субект в първичен регистър — основание за
 * служебно заличаване по чл. 8, ал. 2 ЗППИ (смърт/запрещение на ФЛ,
 * прекратяване/заличаване на ЮЛ). Извиква се от М03 при периодичното
 * равнение на вписаните партиди (чл. 5, ал. 9 от Наредбата).
 */
public interface CheckRegistrySubjectStatus {

    /**
     * @param nationalId     ЕГН/ЛНЧ
     * @param identifierType обявеният вид (TYPEID) — той избира регистъра (ЕСГРАОН или регистър на
     *                       чужденците), не контролната сума. За друг вид справка не се прави и
     *                       резултатът е {@link RegistrySubjectStatus#UNAVAILABLE}.
     */
    RegistrySubjectStatus checkNaturalPerson(RegistryIdentifier registryRecordId, String nationalId,
                                             String identifierType, Actor actor);

    /**
     * @param registrationCode ЕИК — справка в ТР/РЮЛНЦ. {@link LegalEntityStatus#representatives()}
     *                          носи актуалните законни представители по регистъра — М03 ги ползва, за
     *                          да синхронизира представителите на вписаното ЮЛ (виж
     *                          {@code docs/regix-integration.md}).
     */
    LegalEntityStatus checkLegalEntity(RegistryIdentifier registryRecordId, String registrationCode, Actor actor);

    record LegalEntityStatus(RegistrySubjectStatus status, boolean found, List<Manager> representatives) {
        public LegalEntityStatus {
            representatives = representatives == null ? List.of() : List.copyOf(representatives);
        }
    }
}
