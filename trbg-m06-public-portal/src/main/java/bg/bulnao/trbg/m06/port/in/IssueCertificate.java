package bg.bulnao.trbg.m06.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m06.domain.CertificateOfRegistration;

import java.util.Optional;
import java.util.UUID;

/**
 * Удостоверение за вписани обстоятелства с електронна проверка (чл. 1, ал. 1,
 * т. 1 от Наредбата; чл. 52б, ал. 1, т. 4 ЗЕУ).
 */
public interface IssueCertificate {

    CertificateOfRegistration issue(String registrationNumber, Actor actor);

    /**
     * Издава удостоверение от вече заредена партида — заобикаля повторното ѝ
     * търсене по регистрационен номер, когато извикващият вече я държи (напр.
     * self-service ендпойнт, зареждащ партидата по id за проверка на
     * собственост).
     */
    CertificateOfRegistration issue(RegistryRecord record, Actor actor);

    /** Проверка на вече издадено удостоверение по кода му — не изисква идентификация. */
    Optional<CertificateOfRegistration> verify(UUID verificationCode);
}
