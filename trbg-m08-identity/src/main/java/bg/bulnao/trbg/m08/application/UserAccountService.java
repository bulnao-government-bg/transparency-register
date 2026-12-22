package bg.bulnao.trbg.m08.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.BgNationalIdentifiers;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m08.adapter.in.security.TrbgUserDetails;
import bg.bulnao.trbg.m08.domain.RegistrationStatus;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m08.domain.event.UserAccountActivated;
import bg.bulnao.trbg.m08.domain.event.UserAccountApproved;
import bg.bulnao.trbg.m08.domain.event.UserAccountDeactivated;
import bg.bulnao.trbg.m08.domain.event.UserAccountEdited;
import bg.bulnao.trbg.m08.domain.event.UserAccountRejected;
import bg.bulnao.trbg.m08.port.in.ManageInstitutionUsers;
import bg.bulnao.trbg.m08.port.in.ManageUserAccounts;
import bg.bulnao.trbg.m08.port.in.RegisterUserAccount;
import bg.bulnao.trbg.m08.port.out.SignupDecisionNotifierPort;
import bg.bulnao.trbg.m08.port.out.UserAccountRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserAccountService implements RegisterUserAccount, ManageUserAccounts, ManageInstitutionUsers,
        UserDetailsService {

    private final UserAccountRepository userAccountRepository;
    private final AppendJournalEntry journal;
    private final SignupDecisionNotifierPort signupDecisionNotifier;

    public UserAccountService(UserAccountRepository userAccountRepository,
                               AppendJournalEntry journal, SignupDecisionNotifierPort signupDecisionNotifier) {
        this.userAccountRepository = userAccountRepository;
        this.journal = journal;
        this.signupDecisionNotifier = signupDecisionNotifier;
    }

    @Override
    public UserAccount signUpInterestRepresentative(String personIdentifier, String fullName) {
        requireValidPersonIdentifier(personIdentifier);
        requireNoActiveAccount(personIdentifier);
        UserAccount account = UserAccount.signUp(personIdentifier, Actor.Role.INTEREST_REPRESENTATIVE, personIdentifier, fullName);
        return userAccountRepository.save(reusingDeactivatedRow(account));
    }

    @Override
    public UserAccount signUpInstitutionAdmin(String personIdentifier, String fullName, String authorityBodyCode,
                                               byte[] authorizationOrderDocument, String email) {
        requireValidPersonIdentifier(personIdentifier);
        requireNoActiveAccount(personIdentifier);
        UserAccount account = UserAccount.requestApproval(personIdentifier, Actor.Role.INSTITUTION_ADMIN, personIdentifier, fullName, authorityBodyCode,
                authorizationOrderDocument, email);
        return userAccountRepository.save(reusingDeactivatedRow(account));
    }

    public Optional<UserAccount> findByPersonIdentifier(String personIdentifier) {
        return userAccountRepository.findByPersonIdentifier(personIdentifier);
    }

    @Override
    public List<UserAccount> list(RegistrationStatus statusFilter) {
        return statusFilter == null ? userAccountRepository.findAll()
                : userAccountRepository.findByRegistrationStatus(statusFilter);
    }

    @Override
    public UserAccount approve(UUID accountId, Actor actor) {
        UserAccount account = requireById(accountId);
        if (account.role() == Actor.Role.INSTITUTION_ADMIN) {
            requireNoActiveInstitutionAdmin(account.authorityBodyCode(), accountId);
        }
        UserAccount approved = userAccountRepository.save(account.approved());
        journalAccountEvent(new UserAccountApproved(UUID.randomUUID(), RegistryIdentifier.of(accountId),
                Instant.now(), actor), approved);
        if (approved.role() == Actor.Role.INSTITUTION_ADMIN) {
            approved.email().ifPresent(email -> signupDecisionNotifier.notifyInstitutionAdminApproved(
                    email, approved.fullName(), approved.authorityBodyCode(), actor));
        }
        return approved;
    }

    /** Само НАСТОЯЩИЯТ, вече одобрен акаунт да носи INSTITUTION_ADMIN за дадена институция
     * (виж {@code V14__m08_institution_admin.sql} — плосък индекс, не UNIQUE, затова тук).
     * Без тази проверка втора заявка за същия {@code authorityBodyCode} може да получи
     * co-admin достъп до вече одобрената институция (виж код ревюто от 2026-09-05). */
    private void requireNoActiveInstitutionAdmin(String authorityBodyCode, UUID excludingAccountId) {
        boolean alreadyHasAdmin = userAccountRepository.findByAuthorityBodyCode(authorityBodyCode).stream()
                .anyMatch(existing -> !existing.id().equals(excludingAccountId)
                        && existing.role() == Actor.Role.INSTITUTION_ADMIN
                        && existing.active()
                        && existing.registrationStatus() == RegistrationStatus.ACTIVE);
        if (alreadyHasAdmin) {
            throw new DomainException("Институцията вече има одобрен администратор по чл. 5.");
        }
    }

    private static DomainException calendarUserOnlyByInstitution() {
        return new DomainException("CALENDAR_USER се създава само от администратора на институцията.");
    }

    private static void requireAuthorityBody(String authorityBodyCode) {
        if (authorityBodyCode == null || authorityBodyCode.isBlank()) {
            throw new DomainException("За тази роля изберете институция.");
        }
    }

    @Override
    public UserAccount reject(UUID accountId, String reason, Actor actor) {
        UserAccount account = requireById(accountId);
        UserAccount rejected = userAccountRepository.save(account.rejected(reason));
        journalAccountEvent(new UserAccountRejected(UUID.randomUUID(), RegistryIdentifier.of(accountId),
                Instant.now(), actor), rejected);
        rejected.email().ifPresent(email -> signupDecisionNotifier.notifyRejected(email, rejected.fullName(), reason, actor));
        return rejected;
    }

    @Override
    public UserAccount setActive(UUID accountId, boolean active, Actor actor) {
        UserAccount account = requireById(accountId);
        UserAccount updated = account.withActive(active);
        if (active && account.role() == Actor.Role.INSTITUTION_ADMIN) {
            requireNoActiveInstitutionAdmin(account.authorityBodyCode(), accountId);
        }
        return saveActivation(updated, actor);
    }

    private UserAccount saveActivation(UserAccount updated, Actor actor) {
        UserAccount saved = userAccountRepository.save(updated);
        RegistryIdentifier id = RegistryIdentifier.of(saved.id());
        journalAccountEvent(saved.active()
                ? new UserAccountActivated(UUID.randomUUID(), id, Instant.now(), actor)
                : new UserAccountDeactivated(UUID.randomUUID(), id, Instant.now(), actor), saved);
        return saved;
    }

    private UserAccount saveEdit(UserAccount account, Actor actor) {
        UserAccount saved = userAccountRepository.save(account);
        journalAccountEvent(new UserAccountEdited(UUID.randomUUID(), RegistryIdentifier.of(saved.id()),
                Instant.now(), actor), saved);
        return saved;
    }

    @Override
    public UserAccount provision(Actor.Role role, String personIdentifier, String fullName, String authorityBodyCode,
                                 Actor actor) {
        if (role == Actor.Role.CALENDAR_USER) {
            throw calendarUserOnlyByInstitution();
        }
        requireValidPersonIdentifier(personIdentifier);
        requireNewPersonIdentifier(personIdentifier);
        if (role != Actor.Role.INSTITUTION_ADMIN) {
            return saveEdit(UserAccount.provision(personIdentifier, role, personIdentifier, fullName), actor);
        }
        requireAuthorityBody(authorityBodyCode);
        requireNoActiveInstitutionAdmin(authorityBodyCode, null);
        return saveEdit(UserAccount.provisionForAuthorityBody(personIdentifier, role, personIdentifier, fullName,
                authorityBodyCode), actor);
    }

    @Override
    public Optional<byte[]> authorizationOrderDocument(UUID accountId) {
        return requireById(accountId).authorizationOrderDocument();
    }

    @Override
    public UserAccount update(UUID accountId, String fullName, Actor.Role role, String authorityBodyCode, Actor actor) {
        UserAccount account = requireById(accountId);
        if (role == Actor.Role.CALENDAR_USER && account.role() != Actor.Role.CALENDAR_USER) {
            throw calendarUserOnlyByInstitution();
        }
        boolean institutional = role == Actor.Role.INSTITUTION_ADMIN || role == Actor.Role.CALENDAR_USER;
        if (institutional) {
            requireAuthorityBody(authorityBodyCode);
        }
        if (role == Actor.Role.INSTITUTION_ADMIN && account.registrationStatus() == RegistrationStatus.ACTIVE
                && account.active()) {
            requireNoActiveInstitutionAdmin(authorityBodyCode, accountId);
        }
        return saveEdit(account.withAdminEdit(fullName, role, institutional ? authorityBodyCode : null), actor);
    }

    /** Одитен запис за административно действие върху акаунт — виж код ревюто от
     * 2026-09-05: този модул преди изобщо не пишеше в M12, макар да е "споделена
     * audit-log зависимост, ползвана от всеки друг модул" (CLAUDE.md). Не носи */
    private void journalAccountEvent(bg.bulnao.trbg.kernel.DomainEvent event, UserAccount account) {
        journal.append(event, PayloadJson.serialize(new UserAccountPayload(
                account.username(), account.role().name(), account.authorityBodyCode(),
                account.active(), account.registrationStatus().name(), account.rejectionReason().orElse(null))));
    }

    private record UserAccountPayload(String username, String role, String authorityBodyCode, boolean active,
                                       String registrationStatus, String rejectionReason) {
    }

    @Override
    public List<UserAccount> listForInstitution(String callerAuthorityBodyCode) {
        return userAccountRepository.findByAuthorityBodyCode(callerAuthorityBodyCode).stream()
                .filter(a -> a.role() == Actor.Role.CALENDAR_USER)
                .toList();
    }

    @Override
    public UserAccount createCalendarUser(String callerAuthorityBodyCode, String personIdentifier, String fullName,
                                          Actor actor) {
        requireValidPersonIdentifier(personIdentifier);
        requireNewPersonIdentifier(personIdentifier);
        UserAccount account = UserAccount.provisionForAuthorityBody(personIdentifier, Actor.Role.CALENDAR_USER, personIdentifier, fullName, callerAuthorityBodyCode);
        return saveEdit(account, actor);
    }

    @Override
    public UserAccount updateCalendarUser(String callerAuthorityBodyCode, UUID accountId, String fullName,
                                          Actor actor) {
        UserAccount account = requireOwnedByInstitution(callerAuthorityBodyCode, accountId);
        return saveEdit(account.withDetails(fullName, account.personIdentifier()), actor);
    }

    @Override
    public UserAccount setActive(String callerAuthorityBodyCode, UUID accountId, boolean active, Actor actor) {
        UserAccount account = requireOwnedByInstitution(callerAuthorityBodyCode, accountId);
        return saveActivation(account.withActive(active), actor);
    }

    /**
     * "ЕГН/ЛНЧ" тук е едно поле без избор на вид (за разлика от М01 "Вписване в регистъра") —
     * виж {@link BgNationalIdentifiers#validate} за последователността (ЕГН checksum+дата, после
     * ЛНЧ checksum, иначе невалиден).
     */
    private void requireValidPersonIdentifier(String personIdentifier) {
        if (!BgNationalIdentifiers.validate(personIdentifier).valid()) {
            throw new DomainException("Невалидно ЕГН/ЛНЧ.");
        }
    }

    private void requireNewPersonIdentifier(String personIdentifier) {
        if (userAccountRepository.existsByUsername(personIdentifier)) {
            throw new DomainException("Вече има регистриран потребител с ЕГН/ЛНЧ: " + personIdentifier);
        }
    }

    /**
     * Самостоятелна регистрация е позволена, само ако лицето няма АКТИВЕН акаунт —
     * заличен/деактивиран (напр. бивш INSTITUTION_ADMIN на друга институция) НЕ блокира
     * нова заявка (виж {@link #reusingDeactivatedRow}). Едно лице = най-много един акаунт
     * (ЕГН/ЛНЧ е login ключът), затова тук е презапис на съществуващия ред, не втори ред.
     */
    private void requireNoActiveAccount(String personIdentifier) {
        userAccountRepository.findByPersonIdentifier(personIdentifier)
                .filter(UserAccount::active)
                .ifPresent(existing -> {
                    throw new DomainException("Вече има активен потребител с ЕГН/ЛНЧ: " + personIdentifier);
                });
    }

    /**
     * Ако лицето вече има деактивиран/заличен акаунт — новата регистрация презаписва
     * СЪЩИЯ ред (запазва {@code id}/{@code createdAt}), вместо да вмъква втори ред
     * (партиалният unique индекс {@code uq_user_account_person_identifier} не допуска дубликат
     * по ЕГН/ЛНЧ, независимо от {@code active}).
     */
    private UserAccount reusingDeactivatedRow(UserAccount fresh) {
        return userAccountRepository.findByPersonIdentifier(fresh.personIdentifier())
                .map(existing -> UserAccount.restore(existing.id(), fresh.username(),
                        fresh.role(), fresh.personIdentifier(), fresh.fullName(), fresh.active(), existing.createdAt(),
                        fresh.authorityBodyCode(), fresh.registrationStatus(),
                        fresh.authorizationOrderDocument().orElse(null), null, fresh.email().orElse(null)))
                .orElse(fresh);
    }

    private UserAccount requireOwnedByInstitution(String callerAuthorityBodyCode, UUID accountId) {
        UserAccount account = requireById(accountId);
        if (account.role() != Actor.Role.CALENDAR_USER
                || !callerAuthorityBodyCode.equals(account.authorityBodyCode())) {
            // Нарочно същото съобщение като "не съществува" — не издаваме на извикващия,
            // че потребител с това id съществува в друга институция.
            throw new DomainException("Няма потребител с id: " + accountId);
        }
        return account;
    }

    private UserAccount requireById(UUID accountId) {
        return userAccountRepository.findById(accountId)
                .orElseThrow(() -> new DomainException("Няма потребител с id: " + accountId));
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return userAccountRepository.findByUsername(username)
                .map(TrbgUserDetails::new)
                .orElseThrow(() -> new UsernameNotFoundException("Няма потребител с име: " + username));
    }
}
