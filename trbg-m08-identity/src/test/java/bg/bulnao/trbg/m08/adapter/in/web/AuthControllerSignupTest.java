package bg.bulnao.trbg.m08.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m08.adapter.in.security.JwtService;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthOneTimeCodeStore;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthProperties;
import bg.bulnao.trbg.m08.application.EauthLoginService;
import bg.bulnao.trbg.m08.application.EauthSignupService;
import bg.bulnao.trbg.m08.application.UserAccountService;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m08.port.in.RegisterUserAccount;
import bg.bulnao.trbg.m08.port.out.NaturalPersonLookupPort;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthControllerSignupTest {

    /** Регистрацията през dev mock входа се журналира като тази през еАвт. */
    @Test
    @SuppressWarnings("unchecked")
    void mock_signup_is_journalled() {
        RegisterUserAccount register = mock(RegisterUserAccount.class);
        when(register.signUpInterestRepresentative("9005171234", "Иван Тестов"))
                .thenReturn(UserAccount.signUp("9005171234", Actor.Role.INTEREST_REPRESENTATIVE, "9005171234", "Иван Тестов"));
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        AuthController controller = new AuthController(mock(UserAccountService.class), mock(JwtService.class),
                mock(ObjectProvider.class), mock(ObjectProvider.class), mock(EauthLoginService.class),
                mock(EauthOneTimeCodeStore.class), new EauthProperties(EauthProperties.Mode.MOCK, null, null, null, null, null),
                new EauthSignupService(mock(NaturalPersonLookupPort.class), register, journal));

        controller.signUpInterestRepresentative(new AuthController.InterestRepresentativeSignupRequest("9005171234", "Иван Тестов", true));

        verify(journal).append(argThat(e -> e.eventType().equals("UserAccountRegistered")),
                argThat(payload -> payload.contains("CLIENT")));
    }
}
