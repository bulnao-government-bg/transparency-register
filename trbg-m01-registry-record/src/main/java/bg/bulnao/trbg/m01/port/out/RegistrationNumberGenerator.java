package bg.bulnao.trbg.m01.port.out;

import bg.bulnao.trbg.m01.domain.RegistrationNumber;

/** Изходен порт: генериране на публичен регистрационен номер (чл. 6, ал. 4 от Наредбата). */
public interface RegistrationNumberGenerator {

    RegistrationNumber next();
}
