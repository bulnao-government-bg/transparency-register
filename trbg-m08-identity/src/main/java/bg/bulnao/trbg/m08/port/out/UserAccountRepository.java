package bg.bulnao.trbg.m08.port.out;

import bg.bulnao.trbg.m08.domain.RegistrationStatus;
import bg.bulnao.trbg.m08.domain.UserAccount;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository {

    UserAccount save(UserAccount account);

    Optional<UserAccount> findByUsername(String username);

    Optional<UserAccount> findByPersonIdentifier(String personIdentifier);

    Optional<UserAccount> findById(UUID id);

    boolean existsByUsername(String username);

    /** {@code status} null = всички. */
    List<UserAccountSummary> findSummaries(RegistrationStatus status);

    List<UserAccount> findByAuthorityBodyCode(String authorityBodyCode);
}
