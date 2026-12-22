package bg.bulnao.trbg.m02.port.out;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

/**
 * Актуализира законните представители на ЮЛ партида от ТР/БУЛСТАТ (RegiX) преди заявление за
 * заличаване — „при РИ-ЮЛ първо се обновяват данните за представителите" (docs/deregistration.md).
 * Реализира се в М03 върху равнението (М03 зависи от М02, не обратно).
 *
 * <p>Хвърля {@code DomainException}, ако регистърът е недостъпен или ЮЛ е прекратено.
 */
public interface RefreshLegalRepresentatives {

    void refresh(RegistryIdentifier registryRecordId, Actor actor);
}
