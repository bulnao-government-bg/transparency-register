package bg.bulnao.trbg.m08.adapter.in.security;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m08.domain.UserAccount;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthenticationFilterTest {

    private final JwtService jwtService = new JwtService("test-secret-test-secret-test-secret-32b");
    private final UserAccount admin = UserAccount.provision("9005171234", Actor.Role.ADMINISTRATOR,
            "9005171234", "Иван Тестов");
    private final UserDetailsService users = username -> new TrbgUserDetails(admin);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void token_with_the_current_role_authenticates() throws Exception {
        assertThat(authenticate(jwtService.issue(admin.id(), admin.username(), "ADMINISTRATOR"))).isNotNull();
    }

    /** eAuth сесия отпреди повишаването не получава служебни права (заобикаляла cert-only). */
    @Test
    void token_issued_for_another_role_does_not_authenticate() throws Exception {
        assertThat(authenticate(jwtService.issue(admin.id(), admin.username(), "INTEREST_REPRESENTATIVE"))).isNull();
    }

    private Authentication authenticate(String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        new JwtAuthenticationFilter(jwtService, users)
                .doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
