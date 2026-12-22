package bg.bulnao.trbg.m06.port.out;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m06.domain.CertificateOfRegistration;

import java.util.Optional;
import java.util.UUID;

public interface IssuedCertificateRepository {

    void save(CertificateOfRegistration certificate);

    Optional<CertificateOfRegistration> findByVerificationCode(UUID verificationCode);

    /** Последно издаденото удостоверение за тази партида — за "издай ново само ако данните са
     * се променили" (виж {@code CertificateService#issueForDownload}). */
    Optional<CertificateOfRegistration> findLatestByRegistryRecordId(RegistryIdentifier registryRecordId);
}
