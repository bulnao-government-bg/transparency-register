package bg.bulnao.trbg.m10.domain;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

/**
 * Кой вижда едно известие — партида (представител на интереси, по самоличностно
 * съвпадение — виж {@code RegistryRecord#isAccessibleBy}) или вътрешна роля (служебна
 * страна — всеки акаунт с тази роля вижда известието, не само собственик на партида).
 *
 * <p>Институционална страна по чл. 5 (по {@code authorityBodyCode}) НЕ е покрита тук —
 * засега няма нито един тригер за нея (М04/М05 събитията са самоинициирани от
 * институцията); добавя се като трети вариант, когато се появи първият реален тригер.
 */
public sealed interface NotificationTarget {

    record ForRegistryRecord(RegistryIdentifier registryRecordId) implements NotificationTarget {
    }

    record ForRole(Actor.Role role) implements NotificationTarget {
    }
}
