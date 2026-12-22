package bg.bulnao.trbg.config;

import bg.bulnao.trbg.m08.adapter.in.security.JwtAuthenticationFilter;
import bg.bulnao.trbg.m08.adapter.in.security.JwtService;
import bg.bulnao.trbg.m08.adapter.in.security.PartnerJwtAuthenticationFilter;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthSamlAuthenticationFailureHandler;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthSamlAuthenticationSuccessHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Заключва правата за документите на подаването (декларации, пълномощно, приложения — лични
 * данни): само AUDIT_OFFICE_OFFICIAL/ADMINISTRATOR. Без контролери в контекста — пропуснатата
 * заявка стига до DispatcherServlet и връща 404, отказаната спира във веригата с 401/403.
 */
@SpringJUnitWebConfig(SecurityConfigDeclarationDocumentsTest.Beans.class)
class SecurityConfigDeclarationDocumentsTest {

    private static final String LIST = "/api/v1/registry-records/abc/declaration/documents";
    private static final String ONE = LIST + "/sig-1";

    @Configuration
    @EnableWebMvc
    @Import(SecurityConfig.class)
    static class Beans {
        @Bean JwtAuthenticationFilter jwtAuthenticationFilter() {
            return new JwtAuthenticationFilter(Mockito.mock(JwtService.class), Mockito.mock(UserDetailsService.class));
        }
        @Bean PartnerJwtAuthenticationFilter partnerJwtAuthenticationFilter() {
            return new PartnerJwtAuthenticationFilter(Mockito.mock(JwtService.class));
        }
        @Bean EauthSamlAuthenticationSuccessHandler successHandler() {
            return Mockito.mock(EauthSamlAuthenticationSuccessHandler.class);
        }
        @Bean EauthSamlAuthenticationFailureHandler failureHandler() {
            return Mockito.mock(EauthSamlAuthenticationFailureHandler.class);
        }
    }

    @Autowired WebApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void internal_roles_pass() throws Exception {
        for (String role : new String[]{"AUDIT_OFFICE_OFFICIAL", "ADMINISTRATOR"}) {
            for (String path : new String[]{LIST, ONE}) {
                mvc.perform(get(path).with(user("u").roles(role))).andExpect(status().isNotFound());
            }
        }
    }

    @Test
    void external_and_institution_roles_are_forbidden() throws Exception {
        for (String role : new String[]{"INTEREST_REPRESENTATIVE", "LEGAL_REPRESENTATIVE", "AUTHORIZED_PERSON",
                "INSTITUTION_ADMIN", "CALENDAR_USER"}) {
            for (String path : new String[]{LIST, ONE}) {
                mvc.perform(get(path).with(user("u").roles(role))).andExpect(status().isForbidden());
            }
        }
    }

    @Test
    void anonymous_is_unauthorized() throws Exception {
        mvc.perform(get(LIST)).andExpect(status().isUnauthorized());
        mvc.perform(get(ONE)).andExpect(status().isUnauthorized());
    }
}
