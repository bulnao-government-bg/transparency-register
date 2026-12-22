package bg.bulnao.trbg.m08.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m08.port.out.UserAccountRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Проверката е споделена между мок JSON потока и реалния SAML2 поток (виж класовия javadoc). */
class EauthLoginServiceTest {

    private final UserAccountRepository repository = mock(UserAccountRepository.class);
    private final UserAccountService userAccountService = new UserAccountService(repository,
            mock(bg.bulnao.trbg.m12.port.in.AppendJournalEntry.class),
            mock(bg.bulnao.trbg.m08.port.out.SignupDecisionNotifierPort.class));

    @Test
    void authenticate_rejects_when_no_account_registered() {
        when(repository.findByPersonIdentifier("9005171234")).thenReturn(Optional.empty());
        EauthLoginService service = new EauthLoginService(userAccountService, false);

        assertThatThrownBy(() -> service.authenticate("9005171234")).isInstanceOf(DomainException.class);
    }

    @Test
    void authenticate_rejects_deactivated_account() {
        UserAccount account = UserAccount.provision("9005171234", Actor.Role.INTEREST_REPRESENTATIVE,
                "9005171234", "Иван Тестов").withActive(false);
        when(repository.findByPersonIdentifier("9005171234")).thenReturn(Optional.of(account));
        EauthLoginService service = new EauthLoginService(userAccountService, false);

        assertThatThrownBy(() -> service.authenticate("9005171234")).isInstanceOf(DomainException.class);
    }

    @Test
    void authenticate_rejects_internal_role_when_backoffice_cert_only() {
        UserAccount account = UserAccount.provision("0000000001", Actor.Role.ADMINISTRATOR,
                "0000000001", "Админ Админов");
        when(repository.findByPersonIdentifier("0000000001")).thenReturn(Optional.of(account));
        EauthLoginService service = new EauthLoginService(userAccountService, true);

        assertThatThrownBy(() -> service.authenticate("0000000001")).isInstanceOf(DomainException.class);
    }

    @Test
    void needsSignup_when_there_is_no_account_or_the_previous_application_was_rejected() {
        EauthLoginService service = new EauthLoginService(userAccountService, false);
        when(repository.findByPersonIdentifier("1111111111")).thenReturn(Optional.empty());
        UserAccount rejected = UserAccount.requestApproval("2222222222", Actor.Role.INSTITUTION_ADMIN,
                "2222222222", "Мария Тестова", "BG1", null, "m@example.bg").rejected("няма заповед");
        when(repository.findByPersonIdentifier("2222222222")).thenReturn(Optional.of(rejected));

        assertThat(service.needsSignup("1111111111")).isTrue();
        assertThat(service.needsSignup("2222222222")).isTrue();
    }

    @Test
    void does_not_need_signup_when_active_pending_or_deactivated() {
        EauthLoginService service = new EauthLoginService(userAccountService, false);
        UserAccount active = UserAccount.provision("3333333333", Actor.Role.INTEREST_REPRESENTATIVE,
                "3333333333", "Иван");
        UserAccount pending = UserAccount.requestApproval("4444444444", Actor.Role.INSTITUTION_ADMIN,
                "4444444444", "Мария", "BG1", null, "m@example.bg");
        when(repository.findByPersonIdentifier("3333333333")).thenReturn(Optional.of(active));
        when(repository.findByPersonIdentifier("4444444444")).thenReturn(Optional.of(pending));
        when(repository.findByPersonIdentifier("5555555555")).thenReturn(Optional.of(active.withActive(false)));

        assertThat(service.needsSignup("3333333333")).isFalse();
        assertThat(service.needsSignup("4444444444")).isFalse();
        assertThat(service.needsSignup("5555555555")).isFalse();
    }

    @Test
    void authenticate_returns_account_when_active_and_role_allowed() {
        UserAccount account = UserAccount.provision("9005171234", Actor.Role.INTEREST_REPRESENTATIVE,
                "9005171234", "Иван Тестов");
        when(repository.findByPersonIdentifier("9005171234")).thenReturn(Optional.of(account));
        EauthLoginService service = new EauthLoginService(userAccountService, true);

        assertThat(service.authenticate("9005171234")).isEqualTo(account);
    }
}
