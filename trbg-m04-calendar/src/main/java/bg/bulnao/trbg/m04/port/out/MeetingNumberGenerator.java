package bg.bulnao.trbg.m04.port.out;

import bg.bulnao.trbg.m04.domain.MeetingNumber;

/** Изходен порт: генериране на уникален регистрационен номер (чл. 10, ал. 2 от Наредбата). */
public interface MeetingNumberGenerator {

    MeetingNumber next();
}
