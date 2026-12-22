package bg.bulnao.trbg.m08.adapter.out.persistence;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m08.domain.RegistrationStatus;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m08.port.out.UserAccountRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
class UserAccountRepositoryAdapter implements UserAccountRepository {

    private final UserAccountJpaRepository jpaRepository;

    UserAccountRepositoryAdapter(UserAccountJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public UserAccount save(UserAccount account) {
        jpaRepository.save(new UserAccountEntity(account.id(), account.username(),
                account.role().name(), account.personIdentifier(), account.fullName(), account.active(),
                account.createdAt(), account.authorityBodyCode(), account.registrationStatus().name(),
                account.authorizationOrderDocument().orElse(null), account.rejectionReason().orElse(null),
                account.email().orElse(null)));
        return account;
    }

    @Override
    public Optional<UserAccount> findByUsername(String username) {
        return jpaRepository.findByUsername(username).map(UserAccountRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<UserAccount> findByPersonIdentifier(String personIdentifier) {
        return jpaRepository.findByPersonIdentifier(personIdentifier).map(UserAccountRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<UserAccount> findById(UUID id) {
        return jpaRepository.findById(id).map(UserAccountRepositoryAdapter::toDomain);
    }

    @Override
    public boolean existsByUsername(String username) {
        return jpaRepository.existsByUsername(username);
    }

    @Override
    public List<UserAccount> findAll() {
        return jpaRepository.findAll().stream().map(UserAccountRepositoryAdapter::toDomain).toList();
    }

    @Override
    public List<UserAccount> findByRegistrationStatus(RegistrationStatus status) {
        return jpaRepository.findByRegistrationStatus(status.name()).stream()
                .map(UserAccountRepositoryAdapter::toDomain).toList();
    }

    @Override
    public List<UserAccount> findByAuthorityBodyCode(String authorityBodyCode) {
        return jpaRepository.findByAuthorityBodyCode(authorityBodyCode).stream()
                .map(UserAccountRepositoryAdapter::toDomain).toList();
    }

    /**
     * {@code Actor.Role.parse(...)}, не {@code valueOf(...)} — стар потребител с роля, вече премахната от
     * enum-а (виж {@link Actor.Role#UNKNOWN} javadoc), не трябва да чупи реконструкцията ѝ (списък,
     * вход и т.н.), а просто да губи функционалните права, съответстващи на изчезналата роля.
     */
    private static UserAccount toDomain(UserAccountEntity e) {
        return UserAccount.restore(e.getId(), e.getUsername(), Actor.Role.parse(e.getRole()),
                e.getPersonIdentifier(), e.getFullName(), e.isActive(), e.getCreatedAt(), e.getAuthorityBodyCode(),
                RegistrationStatus.valueOf(e.getRegistrationStatus()), e.getAuthorizationOrderDocument(),
                e.getRejectionReason(), e.getEmail());
    }
}
