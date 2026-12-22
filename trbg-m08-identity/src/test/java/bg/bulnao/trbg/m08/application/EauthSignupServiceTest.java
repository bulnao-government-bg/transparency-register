package bg.bulnao.trbg.m08.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.application.EauthSignupService.NameSource;
import bg.bulnao.trbg.m08.application.EauthSignupService.ResolvedName;
import bg.bulnao.trbg.m08.domain.NaturalPersonLookup;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m08.domain.VerifiedIdentity;
import bg.bulnao.trbg.m08.port.in.RegisterUserAccount;
import bg.bulnao.trbg.m08.port.out.NaturalPersonLookupPort;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EauthSignupServiceTest {

    private final NaturalPersonLookupPort lookup = mock(NaturalPersonLookupPort.class);
    private final RegisterUserAccount register = mock(RegisterUserAccount.class);
    private final AppendJournalEntry journal = mock(AppendJournalEntry.class);
    private final EauthSignupService service = new EauthSignupService(lookup, register, journal);

    private VerifiedIdentity identity(String eauthName) {
        return new VerifiedIdentity("9005171234", eauthName);
    }

    @Test
    void name_comes_from_the_register_when_it_has_the_person() {
        when(lookup.lookup("9005171234")).thenReturn(NaturalPersonLookup.found("Иван Петров Иванов"));

        assertThat(service.resolveName(identity("Иван П. Иванов")))
                .isEqualTo(new ResolvedName("Иван Петров Иванов", NameSource.REGIX));
    }

    @Test
    void falls_back_to_the_name_proven_by_eauth_when_the_register_is_unavailable() {
        when(lookup.lookup("9005171234")).thenReturn(NaturalPersonLookup.unavailable());

        assertThat(service.resolveName(identity("Иван Тодоров Георгиев")))
                .isEqualTo(new ResolvedName("Иван Тодоров Георгиев", NameSource.EAUTH));
    }

    @Test
    void no_name_from_either_source_is_refused() {
        when(lookup.lookup("9005171234")).thenReturn(NaturalPersonLookup.unavailable());

        assertThatThrownBy(() -> service.resolveName(identity(null))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> service.resolveName(identity("  "))).isInstanceOf(DomainException.class);
    }

    @Test
    void a_person_recorded_as_deceased_cannot_register_even_if_eauth_has_a_name() {
        when(lookup.lookup("9005171234")).thenReturn(NaturalPersonLookup.deceased());

        assertThatThrownBy(() -> service.resolveName(identity("Иван Тестов"))).isInstanceOf(DomainException.class);
    }

    @Test
    void signup_uses_the_resolved_name_and_journals_only_the_source_without_personal_data() {
        UserAccount account = UserAccount.signUp("9005171234", Actor.Role.INTEREST_REPRESENTATIVE,
                "9005171234", "Иван Петров Иванов");
        when(register.signUpInterestRepresentative("9005171234", "Иван Петров Иванов")).thenReturn(account);

        service.signUpInterestRepresentative(identity("друго"), new ResolvedName("Иван Петров Иванов", NameSource.REGIX));

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(journal).append(any(), payload.capture());
        assertThat(payload.getValue()).contains("REGIX", "INTEREST_REPRESENTATIVE")
                .doesNotContain("Иван").doesNotContain("9005171234");
    }

    @Test
    void failed_signup_is_not_journaled() {
        when(register.signUpInterestRepresentative(eq("9005171234"), any())).thenThrow(new DomainException("вече има"));

        assertThatThrownBy(() -> service.signUpInterestRepresentative(identity(null),
                new ResolvedName("Иван", NameSource.EAUTH))).isInstanceOf(DomainException.class);
        verify(journal, never()).append(any(), any());
    }
}
