package bg.bulnao.trbg.m06.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface IssuedCertificateJpaRepository extends JpaRepository<IssuedCertificateEntity, UUID> {

    /** Най-новото първо — {@code CertificateService} взима само {@code .get(0)}, но простото
     * "най-скорошен по issued_at" изисква сортирана заявка, не {@code findByRegistryRecordId}. */
    List<IssuedCertificateEntity> findByRegistryRecordIdOrderByIssuedAtDesc(UUID registryRecordId);
}
