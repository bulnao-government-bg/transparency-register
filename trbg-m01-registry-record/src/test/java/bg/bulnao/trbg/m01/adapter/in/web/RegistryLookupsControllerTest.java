package bg.bulnao.trbg.m01.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m01.port.out.ParliamentBillLookupPort;
import bg.bulnao.trbg.m01.port.out.PublicConsultationLookupPort;
import bg.bulnao.trbg.m08.adapter.in.security.TrbgUserDetails;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class RegistryLookupsControllerTest {

    private final LookupRegistrySubject lookup = mock(LookupRegistrySubject.class);
    private final RegistryLookupsController controller = new RegistryLookupsController(lookup,
            mock(PublicConsultationLookupPort.class), mock(ParliamentBillLookupPort.class));

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void natural_person_lookups_are_limited_per_account() {
        logIn("9005171234");
        for (int i = 0; i < 30; i++) {
            assertThat(controller.lookupNaturalPerson(
                    new RegistryLookupsController.NaturalPersonLookupRequest("8503229879", "EGN")).getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        assertThat(controller.lookupNaturalPerson(
                    new RegistryLookupsController.NaturalPersonLookupRequest("8503229879", "EGN")).getStatusCode())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        verify(lookup, times(30)).lookupNaturalPerson(any(), any(), any(), any());

        logIn("8503229879");
        assertThat(controller.lookupNaturalPerson(
                    new RegistryLookupsController.NaturalPersonLookupRequest("9005171234", "EGN")).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void legal_entity_lookups_are_limited_per_account() {
        logIn("9005171234");
        for (int i = 0; i < 30; i++) {
            assertThat(controller.lookupCommercialRegister("000000000").getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        assertThat(controller.lookupCommercialRegister("000000000").getStatusCode())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        verify(lookup, times(30)).lookupLegalEntity(any(), any(), any());
    }

    @Test
    void the_limit_frees_up_an_hour_after_each_lookup() {
        HourlyLimit limit = new HourlyLimit(2);
        UUID account = UUID.randomUUID();
        Instant start = Instant.parse("2026-12-05T10:00:00Z");

        assertThat(limit.tryAcquire(account, start)).isTrue();
        assertThat(limit.tryAcquire(account, start.plusSeconds(1800))).isTrue();
        assertThat(limit.tryAcquire(account, start.plusSeconds(3599))).isFalse();
        assertThat(limit.tryAcquire(account, start.plusSeconds(3601))).isTrue();
        assertThat(limit.tryAcquire(account, start.plusSeconds(3602))).isFalse();
    }

    private static void logIn(String personIdentifier) {
        var details = new TrbgUserDetails(UserAccount.provision(personIdentifier, Actor.Role.INTEREST_REPRESENTATIVE,
                personIdentifier, "Тест Тестов"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities()));
    }
}
