package bg.bulnao.trbg.m08.adapter.out.persistence;

import bg.bulnao.trbg.m08.port.out.UserAccountSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface UserAccountJpaRepository extends JpaRepository<UserAccountEntity, UUID> {

    Optional<UserAccountEntity> findByUsername(String username);

    Optional<UserAccountEntity> findByPersonIdentifier(String personIdentifier);

    boolean existsByUsername(String username);

    @Query("""
            select new bg.bulnao.trbg.m08.port.out.UserAccountSummary(u.id, u.username, u.role, u.fullName,
                u.personIdentifier, u.active, u.registrationStatus, u.authorityBodyCode, u.createdAt,
                case when u.authorizationOrderDocument is null then false else true end, u.rejectionReason)
            from UserAccountEntity u""")
    List<UserAccountSummary> findSummaries();

    @Query("""
            select new bg.bulnao.trbg.m08.port.out.UserAccountSummary(u.id, u.username, u.role, u.fullName,
                u.personIdentifier, u.active, u.registrationStatus, u.authorityBodyCode, u.createdAt,
                case when u.authorizationOrderDocument is null then false else true end, u.rejectionReason)
            from UserAccountEntity u
            where u.registrationStatus = :status""")
    List<UserAccountSummary> findSummariesByStatus(@Param("status") String status);

    List<UserAccountEntity> findByAuthorityBodyCode(String authorityBodyCode);
}
