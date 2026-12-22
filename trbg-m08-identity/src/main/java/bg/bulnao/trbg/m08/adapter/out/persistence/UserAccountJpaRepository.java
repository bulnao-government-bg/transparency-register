package bg.bulnao.trbg.m08.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface UserAccountJpaRepository extends JpaRepository<UserAccountEntity, UUID> {

    Optional<UserAccountEntity> findByUsername(String username);

    Optional<UserAccountEntity> findByPersonIdentifier(String personIdentifier);

    boolean existsByUsername(String username);

    List<UserAccountEntity> findByRegistrationStatus(String registrationStatus);

    List<UserAccountEntity> findByAuthorityBodyCode(String authorityBodyCode);
}
