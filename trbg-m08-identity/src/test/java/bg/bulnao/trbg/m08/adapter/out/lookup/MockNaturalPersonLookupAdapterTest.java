package bg.bulnao.trbg.m08.adapter.out.lookup;

import bg.bulnao.trbg.m08.domain.NaturalPersonLookup;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MockNaturalPersonLookupAdapterTest {

    private final MockNaturalPersonLookupAdapter adapter = new MockNaturalPersonLookupAdapter();

    @Test
    void lookup_returns_known_name_for_seeded_test_egn() {
        assertThat(adapter.lookup("9005171234")).isEqualTo(NaturalPersonLookup.found("Иван Тестов Драганов"));
    }

    @Test
    void lookup_returns_a_fixed_generic_string_with_no_part_of_the_input_for_unknown_egn() {
        assertThat(adapter.lookup("1112223334").fullName()).isEqualTo("Регистриран потребител");
        assertThat(adapter.lookup("9999999999").fullName()).isEqualTo("Регистриран потребител");
    }
}
