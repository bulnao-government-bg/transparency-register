package bg.bulnao.trbg.m10.port.out;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.util.List;
import java.util.UUID;

/**
 * Проверка на достъп до партида, без М10 да зависи от М01 (М01 вече зависи от М10, за да
 * праща известия — обратната зависимост би затворила цикъл). Реализацията се закача в
 * trbg-app (единственият модул, който вече зависи и от двата), делегирайки към
 * {@code RegistryRecord#isAccessibleBy}.
 */
public interface RegistryRecordAccessPort {

    boolean isAccessibleBy(RegistryIdentifier registryRecordId, UUID accountId, String personIdentifier);

    /** ID-та на всички партиди, достъпни за акаунта — за брояча на непрочетени съобщения
     * в навигацията ({@code /unread-count}), огледално на "Моите регистрации". */
    List<RegistryIdentifier> accessibleRecordIds(UUID accountId, String personIdentifier);
}
