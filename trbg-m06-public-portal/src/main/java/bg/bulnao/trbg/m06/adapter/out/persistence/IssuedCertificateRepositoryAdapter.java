package bg.bulnao.trbg.m06.adapter.out.persistence;

import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m06.domain.CertificateOfRegistration;
import bg.bulnao.trbg.m06.domain.PublicRegistryEntry;
import bg.bulnao.trbg.m06.port.out.IssuedCertificateRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
class IssuedCertificateRepositoryAdapter implements IssuedCertificateRepository {

    private final IssuedCertificateJpaRepository jpaRepository;

    IssuedCertificateRepositoryAdapter(IssuedCertificateJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void save(CertificateOfRegistration certificate) {
        jpaRepository.save(new IssuedCertificateEntity(
                certificate.verificationCode(), certificate.issuedAt(), PayloadJson.serialize(certificate.snapshot()),
                certificate.registryRecordId() == null ? null : certificate.registryRecordId().asUuid(),
                certificate.document()));
    }

    @Override
    public Optional<CertificateOfRegistration> findByVerificationCode(UUID verificationCode) {
        return jpaRepository.findById(verificationCode).map(this::toDomain);
    }

    @Override
    public Optional<CertificateOfRegistration> findLatestByRegistryRecordId(RegistryIdentifier registryRecordId) {
        return jpaRepository.findByRegistryRecordIdOrderByIssuedAtDesc(registryRecordId.asUuid())
                .stream().findFirst().map(this::toDomain);
    }

    private CertificateOfRegistration toDomain(IssuedCertificateEntity e) {
        return new CertificateOfRegistration(
                e.getVerificationCode(), e.getIssuedAt(), PayloadJson.deserialize(e.getSnapshotJson(), PublicRegistryEntry.class),
                e.getRegistryRecordId() == null ? null : RegistryIdentifier.of(e.getRegistryRecordId()),
                e.getDocument());
    }
}
