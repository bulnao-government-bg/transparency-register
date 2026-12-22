package bg.bulnao.trbg.m01.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistrationNumber;

/**
 * Вписване и публикуване на вече заявена партида (чл. 6, ал. 3 от Наредбата) —
 * генерира регистрационен номер чрез {@code RegistrationNumberGenerator}.
 */
public interface CompleteRegistration {

    RegistrationNumber register(RegistryIdentifier id, Actor actor);
}
