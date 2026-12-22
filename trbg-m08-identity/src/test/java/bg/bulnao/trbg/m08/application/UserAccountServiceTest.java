package bg.bulnao.trbg.m08.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.RegistrationStatus;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m08.port.out.SignupDecisionNotifierPort;
import bg.bulnao.trbg.m08.port.out.UserAccountRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserAccountServiceTest {

    private static final Actor TEST_ACTOR = new Actor.Person("0000000000", Actor.Role.ADMINISTRATOR);
    private static final Actor INSTITUTION_ACTOR = new Actor.Person("8503229879", Actor.Role.INSTITUTION_ADMIN);

    @Test
    void signUpInterestRepresentative_creates_active_account_with_username_equal_to_personIdentifier() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        UserAccount account = service.signUpInterestRepresentative("9005171234", "Иван Тестов Драганов");

        assertThat(account.username()).isEqualTo("9005171234");
        assertThat(account.personIdentifier()).isEqualTo("9005171234");
        assertThat(account.role()).isEqualTo(Actor.Role.INTEREST_REPRESENTATIVE);
        assertThat(account.active()).isTrue();
        assertThat(account.registrationStatus()).isEqualTo(RegistrationStatus.ACTIVE);
        verify(repository).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = RegistrationStatus.class, names = {"PENDING_APPROVAL", "REJECTED"})
    void setActive_cannot_activate_an_account_that_was_not_approved(RegistrationStatus status) {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UserAccount account = institutionAdmin(false, status);
        when(repository.findById(account.id())).thenReturn(Optional.of(account));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.setActive(account.id(), true, TEST_ACTOR))
                .isInstanceOf(DomainException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void setActive_cannot_bring_back_a_second_institution_admin() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UserAccount former = institutionAdmin(false, RegistrationStatus.ACTIVE);
        UserAccount current = institutionAdmin(true, RegistrationStatus.ACTIVE);
        when(repository.findById(former.id())).thenReturn(Optional.of(former));
        when(repository.findByAuthorityBodyCode("1000")).thenReturn(List.of(former, current));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.setActive(former.id(), true, TEST_ACTOR))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("вече има одобрен администратор");
        verify(repository, never()).save(any());
    }

    @Test
    void setActive_reactivates_the_only_approved_institution_admin() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccount only = institutionAdmin(false, RegistrationStatus.ACTIVE);
        when(repository.findById(only.id())).thenReturn(Optional.of(only));
        when(repository.findByAuthorityBodyCode("1000")).thenReturn(List.of(only));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThat(service.setActive(only.id(), true, TEST_ACTOR).active()).isTrue();
    }

    private static UserAccount institutionAdmin(boolean active, RegistrationStatus status) {
        return UserAccount.restore(UUID.randomUUID(), "8503229879", Actor.Role.INSTITUTION_ADMIN,
                "8503229879", "Мария Тестова Николова", active, java.time.Instant.EPOCH, "1000",
                status, null, null, "maria@example.bg");
    }

    @Test
    void signUpInterestRepresentative_rejects_when_active_account_exists() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UserAccount active = UserAccount.provision("9005171234", Actor.Role.INTEREST_REPRESENTATIVE,
                "9005171234", "Иван Тестов Драганов");
        when(repository.findByPersonIdentifier("9005171234")).thenReturn(Optional.of(active));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.signUpInterestRepresentative("9005171234", "Иван Тестов Драганов"))
                .isInstanceOf(DomainException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void signUpInstitutionAdmin_reuses_deactivated_row_instead_of_inserting_second() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID existingId = UUID.randomUUID();
        UserAccount deactivated = UserAccount.restore(existingId, "8503229879", Actor.Role.INSTITUTION_ADMIN,
                "8503229879", "Мария Тестова Николова", false, java.time.Instant.EPOCH, "1000",
                RegistrationStatus.REJECTED, null, "Стар мотив за отказ.", "old-maria@example.bg");
        when(repository.findByPersonIdentifier("8503229879")).thenReturn(Optional.of(deactivated));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        UserAccount account = service.signUpInstitutionAdmin("8503229879", "Мария Тестова Николова", "2000", null,
                "maria@example.bg");

        assertThat(account.id()).isEqualTo(existingId);
        assertThat(account.authorityBodyCode()).isEqualTo("2000");
        assertThat(account.registrationStatus()).isEqualTo(RegistrationStatus.PENDING_APPROVAL);
    }

    @Test
    void signUpInstitutionAdmin_creates_pending_account_with_authorization_document() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));
        byte[] document = "%PDF-1.4 fake order".getBytes();

        UserAccount account = service.signUpInstitutionAdmin("8503229879", "Мария Тестова Николова", "1000",
                document, "maria@example.bg");

        assertThat(account.role()).isEqualTo(Actor.Role.INSTITUTION_ADMIN);
        assertThat(account.active()).isFalse();
        assertThat(account.registrationStatus()).isEqualTo(RegistrationStatus.PENDING_APPROVAL);
        assertThat(account.authorityBodyCode()).isEqualTo("1000");
        assertThat(account.authorizationOrderDocument()).contains(document);
    }

    @Test
    void signUpInstitutionAdmin_rejects_when_active_account_exists() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UserAccount active = UserAccount.provision("8503229879", Actor.Role.INTEREST_REPRESENTATIVE,
                "8503229879", "Мария Тестова Николова");
        when(repository.findByPersonIdentifier("8503229879")).thenReturn(Optional.of(active));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.signUpInstitutionAdmin("8503229879", "Мария Тестова Николова", "1000", null,
                "maria@example.bg"))
                .isInstanceOf(DomainException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void findByPersonIdentifier_delegates_to_repository() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UserAccount account = UserAccount.provision("9005171234", Actor.Role.INTEREST_REPRESENTATIVE,
                "9005171234", "Иван Тестов Драганов");
        when(repository.findByPersonIdentifier("9005171234")).thenReturn(Optional.of(account));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThat(service.findByPersonIdentifier("9005171234")).contains(account);
    }

    @Test
    void approve_activates_pending_institution_admin() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        UserAccount pending = UserAccount.requestApproval("8503229879", Actor.Role.INSTITUTION_ADMIN,
                "8503229879", "Мария Тестова Николова", "MEDIATION_COUNCIL", null, "maria@example.bg");
        when(repository.findById(id)).thenReturn(Optional.of(pending));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        SignupDecisionNotifierPort notifier = mock(SignupDecisionNotifierPort.class);
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), notifier);

        UserAccount approved = service.approve(id, TEST_ACTOR);

        assertThat(approved.active()).isTrue();
        assertThat(approved.registrationStatus()).isEqualTo(RegistrationStatus.ACTIVE);
        verify(notifier).notifyInstitutionAdminApproved("maria@example.bg", "Мария Тестова Николова",
                "MEDIATION_COUNCIL", TEST_ACTOR);
    }

    @Test
    void reject_keeps_account_inactive() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        UserAccount pending = UserAccount.requestApproval("8503229879", Actor.Role.INSTITUTION_ADMIN,
                "8503229879", "Мария Тестова Николова", "MEDIATION_COUNCIL", null, "maria@example.bg");
        when(repository.findById(id)).thenReturn(Optional.of(pending));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        UserAccount rejected = service.reject(id, "Заповедта за упълномощаване не е валидна.", TEST_ACTOR);

        assertThat(rejected.active()).isFalse();
        assertThat(rejected.registrationStatus()).isEqualTo(RegistrationStatus.REJECTED);
        assertThat(rejected.rejectionReason()).contains("Заповедта за упълномощаване не е валидна.");
    }

    @Test
    void reject_requires_non_blank_reason() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        UserAccount pending = UserAccount.requestApproval("8503229879", Actor.Role.INSTITUTION_ADMIN,
                "8503229879", "Мария Тестова Николова", "MEDIATION_COUNCIL", null, "maria@example.bg");
        when(repository.findById(id)).thenReturn(Optional.of(pending));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.reject(id, "  ", TEST_ACTOR)).isInstanceOf(DomainException.class);
    }

    @Test
    void approve_rejects_already_decided_account() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        UserAccount active = UserAccount.provision("petar", Actor.Role.INSTITUTION_ADMIN, null, "Петър");
        when(repository.findById(id)).thenReturn(Optional.of(active));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.approve(id, TEST_ACTOR)).isInstanceOf(DomainException.class);
    }

    @Test
    void list_filters_by_registration_status() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UserAccount pending = UserAccount.requestApproval("8503229879", Actor.Role.INSTITUTION_ADMIN,
                "8503229879", "Мария Тестова Николова", "MEDIATION_COUNCIL", null, "maria@example.bg");
        when(repository.findByRegistrationStatus(RegistrationStatus.PENDING_APPROVAL)).thenReturn(List.of(pending));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        List<UserAccount> pendingAccounts = service.list(RegistrationStatus.PENDING_APPROVAL);

        assertThat(pendingAccounts).containsExactly(pending);
    }

    @Test
    void setActive_toggles_active_flag_without_changing_registration_status() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        UserAccount active = UserAccount.provision("ivan", Actor.Role.AUDIT_OFFICE_OFFICIAL, null, "Иван");
        when(repository.findById(id)).thenReturn(Optional.of(active));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        UserAccount deactivated = service.setActive(id, false, TEST_ACTOR);

        assertThat(deactivated.active()).isFalse();
        assertThat(deactivated.registrationStatus()).isEqualTo(RegistrationStatus.ACTIVE);
    }

    @Test
    void provision_derives_username_and_random_password_from_personIdentifier() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        UserAccount account = service.provision(Actor.Role.AUDIT_OFFICE_OFFICIAL, "9005171234", "Одитор Одиторов",
                null, TEST_ACTOR);

        assertThat(account.username()).isEqualTo("9005171234");
        assertThat(account.role()).isEqualTo(Actor.Role.AUDIT_OFFICE_OFFICIAL);
        assertThat(account.active()).isTrue();
    }

    @Test
    void update_changes_fullName_role_authorityBodyCode_but_not_personIdentifier() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        UserAccount account = UserAccount.provision("1111111111", Actor.Role.AUDIT_OFFICE_OFFICIAL,
                "1111111111", "Одитор Одиторов");
        when(repository.findById(id)).thenReturn(Optional.of(account));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        UserAccount updated = service.update(id, "Ново Име", Actor.Role.INSTITUTION_ADMIN, "1000", TEST_ACTOR);

        assertThat(updated.fullName()).isEqualTo("Ново Име");
        assertThat(updated.role()).isEqualTo(Actor.Role.INSTITUTION_ADMIN);
        assertThat(updated.authorityBodyCode()).isEqualTo("1000");
        assertThat(updated.personIdentifier()).isEqualTo("1111111111");
    }

    @Test
    void authorizationOrderDocument_returns_stored_bytes() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        byte[] document = "%PDF-1.4 fake order".getBytes();
        UserAccount pending = UserAccount.requestApproval("8503229879", Actor.Role.INSTITUTION_ADMIN,
                "8503229879", "Мария Тестова Николова", "MEDIATION_COUNCIL", document, "maria@example.bg");
        when(repository.findById(id)).thenReturn(Optional.of(pending));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThat(service.authorizationOrderDocument(id)).contains(document);
    }

    @Test
    void listForInstitution_returns_only_calendar_users_of_that_institution() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UserAccount calendarUser = UserAccount.provisionForAuthorityBody("kalina", Actor.Role.CALENDAR_USER, null, "Калина Иванова", "MEDIATION_COUNCIL");
        UserAccount otherRoleSameInstitution = UserAccount.provisionForAuthorityBody("petar", Actor.Role.INSTITUTION_ADMIN, null, "Петър Петров", "MEDIATION_COUNCIL");
        when(repository.findByAuthorityBodyCode("MEDIATION_COUNCIL"))
                .thenReturn(List.of(calendarUser, otherRoleSameInstitution));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        List<UserAccount> result = service.listForInstitution("MEDIATION_COUNCIL");

        assertThat(result).containsExactly(calendarUser);
    }

    @Test
    void createCalendarUser_scopes_new_account_to_caller_institution() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        UserAccount account = service.createCalendarUser("MEDIATION_COUNCIL", "9005171234", "Калина Иванова", INSTITUTION_ACTOR);

        assertThat(account.role()).isEqualTo(Actor.Role.CALENDAR_USER);
        assertThat(account.authorityBodyCode()).isEqualTo("MEDIATION_COUNCIL");
        assertThat(account.username()).isEqualTo("9005171234");
        assertThat(account.active()).isTrue();
    }

    @Test
    void createCalendarUser_rejects_implausible_personIdentifier() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.createCalendarUser("MEDIATION_COUNCIL", "1234567890", "Калина Иванова", INSTITUTION_ACTOR))
                .isInstanceOf(DomainException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void updateCalendarUser_updates_details_for_own_institution_account() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        UserAccount ownUser = UserAccount.provisionForAuthorityBody("kalina", Actor.Role.CALENDAR_USER, "1234567890", "Калина Иванова", "MEDIATION_COUNCIL");
        when(repository.findById(id)).thenReturn(Optional.of(ownUser));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        UserAccount updated = service.updateCalendarUser("MEDIATION_COUNCIL", id, "Калина Петрова", INSTITUTION_ACTOR);

        assertThat(updated.fullName()).isEqualTo("Калина Петрова");
        assertThat(updated.personIdentifier()).isEqualTo("1234567890");
    }

    @Test
    void updateCalendarUser_rejects_account_from_another_institution() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        UserAccount otherInstitutionUser = UserAccount.provisionForAuthorityBody("ivan", Actor.Role.CALENDAR_USER, null, "Иван Иванов", "OTHER_COUNCIL");
        when(repository.findById(id)).thenReturn(Optional.of(otherInstitutionUser));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.updateCalendarUser("MEDIATION_COUNCIL", id, "Ново име", INSTITUTION_ACTOR))
                .isInstanceOf(DomainException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void setActive_for_institution_rejects_account_from_another_institution() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        UserAccount otherInstitutionUser = UserAccount.provisionForAuthorityBody("ivan", Actor.Role.CALENDAR_USER, null, "Иван Иванов", "OTHER_COUNCIL");
        when(repository.findById(id)).thenReturn(Optional.of(otherInstitutionUser));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.setActive("MEDIATION_COUNCIL", id, false, INSTITUTION_ACTOR))
                .isInstanceOf(DomainException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void setActive_for_institution_succeeds_for_own_calendar_user() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UUID id = UUID.randomUUID();
        UserAccount ownUser = UserAccount.provisionForAuthorityBody("kalina", Actor.Role.CALENDAR_USER, null, "Калина Иванова", "MEDIATION_COUNCIL");
        when(repository.findById(id)).thenReturn(Optional.of(ownUser));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        UserAccount result = service.setActive("MEDIATION_COUNCIL", id, false, INSTITUTION_ACTOR);

        assertThat(result.active()).isFalse();
    }

    /** Кой и кога е дал или спрял достъп за вписване на срещи трябва да личи в одитния журнал. */
    @Test
    void institution_actions_on_calendar_users_are_journalled_with_the_institution_admin() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        UserAccountService service = new UserAccountService(repository, journal, mock(SignupDecisionNotifierPort.class));

        UserAccount created = service.createCalendarUser("MEDIATION_COUNCIL", "9005171234", "Калина Иванова",
                INSTITUTION_ACTOR);
        when(repository.findById(created.id())).thenReturn(Optional.of(created));
        service.updateCalendarUser("MEDIATION_COUNCIL", created.id(), "Калина Петрова", INSTITUTION_ACTOR);
        service.setActive("MEDIATION_COUNCIL", created.id(), false, INSTITUTION_ACTOR);
        service.setActive("MEDIATION_COUNCIL", created.id(), true, INSTITUTION_ACTOR);

        var events = org.mockito.ArgumentCaptor.forClass(bg.bulnao.trbg.kernel.DomainEvent.class);
        verify(journal, times(4)).append(events.capture(), any());
        assertThat(events.getAllValues()).extracting(bg.bulnao.trbg.kernel.DomainEvent::eventType)
                .containsExactly("UserAccountEdited", "UserAccountEdited", "UserAccountDeactivated", "UserAccountActivated");
        assertThat(events.getAllValues()).extracting(bg.bulnao.trbg.kernel.DomainEvent::actor)
                .containsOnly(INSTITUTION_ACTOR);
    }

    @Test
    void provision_of_an_institution_admin_requires_a_free_institution() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(repository.findByAuthorityBodyCode("2000"))
                .thenReturn(List.of(institutionAdmin(true, RegistrationStatus.ACTIVE)));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.provision(Actor.Role.INSTITUTION_ADMIN, "9005171234", "Иван", " ", TEST_ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("институция");
        assertThatThrownBy(() -> service.provision(Actor.Role.INSTITUTION_ADMIN, "9005171234", "Иван", "2000", TEST_ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("администратор");
        verify(repository, never()).save(any());

        assertThat(service.provision(Actor.Role.INSTITUTION_ADMIN, "9005171234", "Иван", "1000", TEST_ACTOR)
                .authorityBodyCode()).isEqualTo("1000");
        assertThat(service.provision(Actor.Role.ADMINISTRATOR, "8503229879", "Мария", "1000", TEST_ACTOR)
                .authorityBodyCode()).isNull();
    }

    @Test
    void provision_refuses_calendar_users_and_invalid_identifiers() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.provision(Actor.Role.CALENDAR_USER, "9005171234", "Калина", "1000", TEST_ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("администратора на институцията");
        assertThatThrownBy(() -> service.provision(Actor.Role.ADMINISTRATOR, "1234567890", "Иван", null, TEST_ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("ЕГН");
        verify(repository, never()).save(any());
    }

    @Test
    void update_keeps_the_institution_consistent_with_the_role() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserAccount official = UserAccount.provision("9005171234", Actor.Role.AUDIT_OFFICE_OFFICIAL, "9005171234", "Иван");
        UserAccount calendarUser = UserAccount.provisionForAuthorityBody("8503229879", Actor.Role.CALENDAR_USER,
                "8503229879", "Калина", "1000");
        when(repository.findById(official.id())).thenReturn(Optional.of(official));
        when(repository.findById(calendarUser.id())).thenReturn(Optional.of(calendarUser));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.update(official.id(), "Иван", Actor.Role.CALENDAR_USER, "1000", TEST_ACTOR))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> service.update(official.id(), "Иван", Actor.Role.INSTITUTION_ADMIN, null, TEST_ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("институция");
        assertThatThrownBy(() -> service.update(calendarUser.id(), "Калина", Actor.Role.CALENDAR_USER, "", TEST_ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("институция");
        verify(repository, never()).save(any());

        assertThat(service.update(calendarUser.id(), "Калина П.", Actor.Role.CALENDAR_USER, "1000", TEST_ACTOR)
                .authorityBodyCode()).isEqualTo("1000");
        assertThat(service.update(official.id(), "Иван", Actor.Role.ADMINISTRATOR, "1000", TEST_ACTOR)
                .authorityBodyCode()).isNull();
    }

    @Test
    void loadUserByUsername_throws_when_not_found() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        when(repository.findByUsername("missing")).thenReturn(Optional.empty());
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        assertThatThrownBy(() -> service.loadUserByUsername("missing"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void loadUserByUsername_wraps_account_with_role_authority() {
        UserAccountRepository repository = mock(UserAccountRepository.class);
        UserAccount account = UserAccount.provision("admin", Actor.Role.ADMINISTRATOR, null, "Admin");
        when(repository.findByUsername("admin")).thenReturn(Optional.of(account));
        UserAccountService service = new UserAccountService(repository, mock(AppendJournalEntry.class), mock(SignupDecisionNotifierPort.class));

        UserDetails userDetails = service.loadUserByUsername("admin");

        assertThat(userDetails.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_ADMINISTRATOR");
    }
}
