package bg.bulnao.trbg.m09.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ManagerTest {

    private static Manager m(String id, String type) {
        return new Manager(id, type, PersonName.ofFullName("Иван Иванов"), "Управители");
    }

    @Test
    void national_id_is_case_insensitive_and_needs_identifier() {
        for (String t : new String[] {"EGN", "egn", "LNCh", "lnch", "LNCH"}) {
            assertThat(m("123", t).isNationalId()).as(t).isTrue();
        }
        assertThat(m("1975-08-02", "OTHER").isNationalId()).isFalse();
        assertThat(m("", "EGN").isNationalId()).isFalse();
        assertThat(m(null, "EGN").isNationalId()).isFalse();
        assertThat(m("123", null).isNationalId()).isFalse();
    }

    @Test
    void foreign_is_case_insensitive() {
        assertThat(m("", "OTHER").isForeign()).isTrue();
        assertThat(m("", "other").isForeign()).isTrue();
        assertThat(m("1", "EGN").isForeign()).isFalse();
        assertThat(m("1", null).isForeign()).isFalse();
    }
}
