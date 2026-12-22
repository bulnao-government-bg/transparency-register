package bg.bulnao.trbg.m01.adapter.in.web;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m01.adapter.in.web.RegistryRecordController.OriginalName;
import bg.bulnao.trbg.m01.adapter.in.web.RegistryRecordController.RepresentativeEditRequest;
import bg.bulnao.trbg.m01.domain.Person;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Чужденци без ЕГН/ЛНЧ имат за "идентификатор" датата си на раждане — тя не ги различава. */
class RegistryRecordControllerRepresentativesTest {

    private static final String BORN = "1980-05-05";
    private static final Person JOHN = foreigner("John", "Smith");
    private static final Person ANNA = foreigner("Anna", "Muller");

    @Test
    void renaming_one_of_two_people_born_the_same_day_leaves_the_other_alone() {
        List<Person> result = RegistryRecordController.updateRepresentatives(List.of(JOHN, ANNA),
                List.of(edit("Johnny", "Smith", JOHN), edit("Anna", "Muller", ANNA)));

        assertThat(result).extracting(Person::fullName).containsExactly("Johnny Smith", "Anna Muller");
    }

    @Test
    void removing_one_of_two_people_born_the_same_day_removes_that_one() {
        List<Person> result = RegistryRecordController.updateRepresentatives(List.of(JOHN, ANNA),
                List.of(edit("Anna", "Muller", ANNA)));

        assertThat(result).containsExactly(ANNA);
    }

    @Test
    void a_shared_birth_date_without_the_original_name_is_rejected_instead_of_guessed() {
        assertThatThrownBy(() -> RegistryRecordController.updateRepresentatives(List.of(JOHN, ANNA),
                List.of(edit("John", "Smith", null), edit("Anna", "Muller", null))))
                .isInstanceOf(DomainException.class).hasMessageContaining("Презаредете");
    }

    @Test
    void a_unique_identifier_still_works_without_the_original_name() {
        List<Person> result = RegistryRecordController.updateRepresentatives(List.of(JOHN),
                List.of(edit("Johnny", "Smith", null)));

        assertThat(result).extracting(Person::fullName).containsExactly("Johnny Smith");
    }

    private static Person foreigner(String givenName, String familyName) {
        return new Person("OTHER", BORN, givenName, Optional.empty(), familyName, Optional.of("MANUAL"));
    }

    private static RepresentativeEditRequest edit(String givenName, String familyName, Person original) {
        return new RepresentativeEditRequest(BORN, givenName, null, familyName,
                original == null ? null : new OriginalName(original.givenName(), "", original.familyName()));
    }
}
