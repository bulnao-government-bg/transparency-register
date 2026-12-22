package bg.bulnao.trbg.m04.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

/**
 * Оттегляне на грешно подадена среща — позволено само в 3-дневен срок от
 * получаването на уникалния номер (чл. 10, ал. 3 от Наредбата, същият
 * прозорец като {@link AmendMeeting}). Извън прозореца хвърля
 * {@link bg.bulnao.trbg.kernel.DomainException}.
 */
public interface CancelMeeting {

    void cancel(RegistryIdentifier meetingId, String reason, Actor actor);
}
