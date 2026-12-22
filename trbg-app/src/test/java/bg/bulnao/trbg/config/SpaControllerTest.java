package bg.bulnao.trbg.config;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Презареждане на дълбока страница от публичния фронтенд трябва да връща index.html. */
class SpaControllerTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new SpaController()).build();

    @ParameterizedTest
    @ValueSource(strings = {"/", "/search", "/registry/2605000030000017", "/account/meetings/new",
            "/account/registrations/1/particulars", "/account/registrations/1/draft-acts",
            "/account/meetings/1/edit", "/account/a/b/c/d/e"})
    void client_routes_are_forwarded_to_the_app_shell(String path) throws Exception {
        mvc.perform(get(path)).andExpect(forwardedUrl("/index.html"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/assets/index-abc.js", "/favicon.svg", "/api/v1/registry-records/1/declaration"})
    void files_and_deep_api_paths_are_not_swallowed(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isNotFound());
    }
}
