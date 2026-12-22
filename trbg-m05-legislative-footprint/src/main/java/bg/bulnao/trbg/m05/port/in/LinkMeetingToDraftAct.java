package bg.bulnao.trbg.m05.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.MeetingNumber;

/**
 * Отбелязване от органа по чл. 5, че темата на дадена среща е станала част от
 * съдържанието на публикувания проект на акт (чл. 11, ал. 1 от Наредбата).
 * Проверява, че срещата съществува в М04, преди да свърже номера ѝ.
 */
public interface LinkMeetingToDraftAct {

    void link(RegistryIdentifier draftActId, MeetingNumber meetingNumber, Actor actor);
}
