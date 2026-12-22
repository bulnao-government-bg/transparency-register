package bg.bulnao.trbg.m08.adapter.out.lookup;

import bg.bulnao.trbg.m08.domain.NaturalPersonLookup;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RegixNaturalPersonLookupAdapterTest {

    private static final String EGN = "9005171234"; // валидно ЕГН (контролна цифра), същото като в мок сийда

    private final LookupRegistrySubject regix = mock(LookupRegistrySubject.class);
    private final RegixNaturalPersonLookupAdapter adapter = new RegixNaturalPersonLookupAdapter(regix);

    private void regixReturns(Optional<LookupRegistrySubject.NaturalPerson> person) {
        when(regix.lookupNaturalPerson(eq(EGN), eq("EGN"), any(), any())).thenReturn(person);
    }

    @Test
    void found_person_yields_the_full_name_from_the_register() {
        regixReturns(Optional.of(new LookupRegistrySubject.NaturalPerson(
                new PersonName("Иван", "Петров", "Иванов"), LocalDate.of(1990, 5, 17), false)));

        assertThat(adapter.lookup(EGN)).isEqualTo(NaturalPersonLookup.found("Иван Петров Иванов"));
    }

    @Test
    void deceased_person_is_reported_as_deceased_not_as_a_name() {
        regixReturns(Optional.of(new LookupRegistrySubject.NaturalPerson(
                new PersonName("Иван", null, "Иванов"), LocalDate.of(1950, 1, 1), true)));

        assertThat(adapter.lookup(EGN).status()).isEqualTo(NaturalPersonLookup.Status.DECEASED);
    }

    @Test
    void empty_regix_answer_or_empty_name_is_unavailable() {
        regixReturns(Optional.empty());
        assertThat(adapter.lookup(EGN).status()).isEqualTo(NaturalPersonLookup.Status.UNAVAILABLE);

        regixReturns(Optional.of(new LookupRegistrySubject.NaturalPerson(PersonName.empty(), null, false)));
        assertThat(adapter.lookup(EGN).status()).isEqualTo(NaturalPersonLookup.Status.UNAVAILABLE);
    }

    @Test
    void identifier_that_is_neither_egn_nor_lnch_never_reaches_regix() {
        assertThat(adapter.lookup("123").status()).isEqualTo(NaturalPersonLookup.Status.UNAVAILABLE);

        verifyNoInteractions(regix);
    }
}
