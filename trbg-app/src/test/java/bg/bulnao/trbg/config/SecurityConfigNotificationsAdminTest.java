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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Изходящите е-писма (с адреси) и шаблоните — само ADMINISTRATOR; служебната опашка
 * остава за двете вътрешни роли. Без контролери: пропусната заявка → 404, отказана → 403.
 */
@SpringJUnitWebConfig(SecurityConfigNotificationsAdminTest.Beans.class)
class SecurityConfigNotificationsAdminTest {

    private static final String EMAILS = "/api/v1/notifications/emails";
    private static final String TEMPLATES = "/api/v1/notification-templates";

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
    void administrator_passes() throws Exception {
        mvc.perform(get(EMAILS).with(user("u").roles("ADMINISTRATOR"))).andExpect(status().isNotFound());
        mvc.perform(get(TEMPLATES).with(user("u").roles("ADMINISTRATOR"))).andExpect(status().isNotFound());
        mvc.perform(put(TEMPLATES + "/X").with(user("u").roles("ADMINISTRATOR"))).andExpect(status().isNotFound());
    }

    @Test
    void audit_office_official_is_forbidden_but_keeps_the_work_queue() throws Exception {
        mvc.perform(get(EMAILS).with(user("u").roles("AUDIT_OFFICE_OFFICIAL"))).andExpect(status().isForbidden());
        mvc.perform(get(TEMPLATES).with(user("u").roles("AUDIT_OFFICE_OFFICIAL"))).andExpect(status().isForbidden());
        mvc.perform(put(TEMPLATES + "/X").with(user("u").roles("AUDIT_OFFICE_OFFICIAL"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/notifications/work-queue").with(user("u").roles("AUDIT_OFFICE_OFFICIAL")))
                .andExpect(status().isNotFound());
    }

    @Test
    void external_roles_are_forbidden() throws Exception {
        for (String role : new String[]{"INTEREST_REPRESENTATIVE", "INSTITUTION_ADMIN", "CALENDAR_USER"}) {
            mvc.perform(get(EMAILS).with(user("u").roles(role))).andExpect(status().isForbidden());
            mvc.perform(get(TEMPLATES).with(user("u").roles(role))).andExpect(status().isForbidden());
        }
    }
}
