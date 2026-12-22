package bg.bulnao.trbg.m05.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.MeetingNumber;

/**
 * Разкачване на грешно/погрешно свързана среща от проект на акт (корекция на
 * {@link LinkMeetingToDraftAct}) — записва се в одитния журнал, както свързването.
 */
public interface UnlinkMeetingFromDraftAct {

    void unlink(RegistryIdentifier draftActId, MeetingNumber meetingNumber, Actor actor);
}
