package bg.bulnao.trbg.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {@code HEAD} изпълнява същия метод на контролера като {@code GET}, затова правилата не са по метод;
 * справките за лица и дружества са само за ролите, чиито формуляри ги ползват. Без контролери: пропуснатата
 * заявка връща 404. */
@SpringJUnitWebConfig(SecurityConfigDeclarationDocumentsTest.Beans.class)
class SecurityConfigLookupsAndHeadTest {

    private static final String[] EXTERNAL = {"INTEREST_REPRESENTATIVE", "LEGAL_REPRESENTATIVE", "AUTHORIZED_PERSON"};
    private static final String[] OTHERS = {"INSTITUTION_ADMIN", "CALENDAR_USER", "AUDIT_OFFICE_OFFICIAL", "ADMINISTRATOR"};

    @Autowired WebApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void head_follows_the_get_rules() throws Exception {
        String base = "/api/v1/registry-records/abc/";
        for (String path : new String[]{base + "declaration/documents", base + "declaration/documents/sig-1"}) {
            mvc.perform(head(path).with(user("u").roles("INTEREST_REPRESENTATIVE"))).andExpect(status().isForbidden());
            mvc.perform(head(path).with(user("u").roles("ADMINISTRATOR"))).andExpect(status().isNotFound());
        }
        mvc.perform(head(base + "certificate/pdf").with(user("u").roles("LEGAL_REPRESENTATIVE")))
                .andExpect(status().isForbidden());
        mvc.perform(head(base + "deregistration-request/preview").with(user("u").roles("CALENDAR_USER")))
                .andExpect(status().isForbidden());
    }

    /** F5 проверява портала с HEAD /; API-то остава затворено и за HEAD. */
    @Test
    void head_on_the_portal_is_public_but_not_on_the_api() throws Exception {
        assertThat(mvc.perform(head("/")).andReturn().getResponse().getStatus()).isNotIn(401, 403);
        mvc.perform(head("/api/v1/meetings")).andExpect(status().isUnauthorized());
        mvc.perform(head("/api/v1/something-new")).andExpect(status().isUnauthorized());
    }

    @Test
    void person_and_company_lookups_are_only_for_the_external_roles() throws Exception {
        for (String path : new String[]{"/api/v1/registry-lookups/natural-person",
                "/api/v1/registry-lookups/commercial-register"}) {
            for (String role : EXTERNAL) {
                mvc.perform(get(path).with(user("u").roles(role))).andExpect(status().isNotFound());
            }
            for (String role : OTHERS) {
                mvc.perform(get(path).with(user("u").roles(role))).andExpect(status().isForbidden());
                mvc.perform(head(path).with(user("u").roles(role))).andExpect(status().isForbidden());
            }
        }
        // справките за проекти на актове се ползват и при вписване на среща
        mvc.perform(get("/api/v1/registry-lookups/parliament-bill").with(user("u").roles("CALENDAR_USER")))
                .andExpect(status().isNotFound());
    }
}
