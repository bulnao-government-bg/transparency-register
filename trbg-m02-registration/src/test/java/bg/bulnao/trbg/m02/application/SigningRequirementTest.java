package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.m01.domain.Person;
import bg.bulnao.trbg.m02.application.SigningRequirement.Verdict;
import bg.bulnao.trbg.m09.domain.RepresentationMode;
import bg.bulnao.trbg.m09.domain.SigningInfo;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static bg.bulnao.trbg.m09.domain.RepresentationMode.JOINTLY;
import static bg.bulnao.trbg.m09.domain.RepresentationMode.OTHER;
import static bg.bulnao.trbg.m09.domain.RepresentationMode.SEVERALLY;
import static bg.bulnao.trbg.m09.domain.RepresentationMode.UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;

class SigningRequirementTest {

    private static final Person A = person("1", "Иван", "Иванов", "REGIX");
    private static final Person B = person("2", "Петър", "Петров", "REGIX");
    private static final Person C = person("3", "Мария", "Георгиева", "REGIX");
    private static final Person M = person("9", "Ръчен", "Въведен", null);

    private static Person person(String id, String given, String family, String source) {
        return new Person("EGN", id, given, Optional.empty(), family, Optional.ofNullable(source));
    }

    private static SigningInfo repr(RepresentationMode mode, int people, List<String> ids, String note) {
        return new SigningInfo(UNKNOWN, 0, List.of(), mode, people, ids, note);
    }

    @Test
    void severally_one_signature_is_direct() {
        var r = SigningRequirement.evaluate(repr(SEVERALLY, 2, List.of("1", "2"), null), List.of(A, B), Set.of("1"));
        assertThat(r.verdict()).isEqualTo(Verdict.DIRECT);
    }

    @Test
    void single_person_list_is_direct_even_if_jointly() {
        var r = SigningRequirement.evaluate(repr(JOINTLY, 1, List.of("1"), null), List.of(A), Set.of("1"));
        assertThat(r.verdict()).isEqualTo(Verdict.DIRECT);
    }

    @Test
    void jointly_requires_all() {
        var r = SigningRequirement.evaluate(repr(JOINTLY, 2, List.of("1", "2"), null), List.of(A, B), Set.of("1"));
        assertThat(r.verdict()).isEqualTo(Verdict.NOT_SATISFIED);
        assertThat(r.note().orElseThrow()).contains("Петър Петров");
    }

    @Test
    void jointly_all_signed_is_direct() {
        var r = SigningRequirement.evaluate(repr(JOINTLY, 2, List.of("1", "2"), null), List.of(A, B), Set.of("1", "2"));
        assertThat(r.verdict()).isEqualTo(Verdict.DIRECT);
    }

    @Test
    void jointly_with_unidentified_goes_to_review() {
        var r = SigningRequirement.evaluate(repr(JOINTLY, 3, List.of("1", "2"), null), List.of(A, B), Set.of("1", "2"));
        assertThat(r.verdict()).isEqualTo(Verdict.REVIEW);
        assertThat(r.note().orElseThrow()).contains("1 лица без ЕГН/ЛНЧ");
    }

    @Test
    void other_way_goes_to_review_with_note() {
        var r = SigningRequirement.evaluate(repr(OTHER, 2, List.of("1", "2"), "заедно с прокуриста"),
                List.of(A, B), Set.of("1"));
        assertThat(r.verdict()).isEqualTo(Verdict.REVIEW);
        assertThat(r.note().orElseThrow()).contains("заедно с прокуриста");
    }

    @Test
    void either_list_suffices() {
        var info = new SigningInfo(JOINTLY, 2, List.of("1", "2"), SEVERALLY, 1, List.of("3"));
        var r = SigningRequirement.evaluate(info, List.of(A, B, C), Set.of("3"));
        assertThat(r.verdict()).isEqualTo(Verdict.DIRECT);
    }

    @Test
    void manual_representative_does_not_count_when_tr_data_exists() {
        var r = SigningRequirement.evaluate(repr(SEVERALLY, 1, List.of("1"), null), List.of(A, M), Set.of("9"));
        assertThat(r.verdict()).isEqualTo(Verdict.NOT_SATISFIED);
    }

    @Test
    void no_tr_data_any_signature_goes_to_review() {
        var r = SigningRequirement.evaluate(SigningInfo.UNKNOWN, List.of(M), Set.of("9"));
        assertThat(r.verdict()).isEqualTo(Verdict.REVIEW);
    }

    @Test
    void no_signatures_is_not_satisfied() {
        var r = SigningRequirement.evaluate(SigningInfo.UNKNOWN, List.of(M), Set.of());
        assertThat(r.verdict()).isEqualTo(Verdict.NOT_SATISFIED);
    }

    @Test
    void unknown_single_person_goes_to_review() {
        var r = SigningRequirement.evaluate(repr(UNKNOWN, 1, List.of("1"), null), List.of(A), Set.of("1"));
        assertThat(r.verdict()).isEqualTo(Verdict.REVIEW);
    }

    @Test
    void hint_natural_person() {
        assertThat(SigningRequirement.hint(SigningInfo.UNKNOWN, false))
                .isEqualTo("Подпишете декларацията с квалифициран електронен подпис.");
    }

    @Test
    void hint_severally_wins_over_jointly() {
        var info = new SigningInfo(JOINTLY, 2, List.of("1", "2"), SEVERALLY, 2, List.of("3", "4"));
        assertThat(SigningRequirement.hint(info, true))
                .isEqualTo("Достатъчна е декларация от един от изброените представляващи.");
    }

    @Test
    void hint_single_person_list_is_severally() {
        assertThat(SigningRequirement.hint(repr(JOINTLY, 1, List.of("1"), null), true))
                .isEqualTo("Достатъчна е декларация от един от изброените представляващи.");
    }

    @Test
    void hint_jointly() {
        assertThat(SigningRequirement.hint(repr(JOINTLY, 2, List.of("1", "2"), null), true))
                .isEqualTo("Необходими са декларации от всички изброени представляващи.");
    }

    @Test
    void hint_names_the_reason_for_review() {
        assertThat(SigningRequirement.hint(repr(OTHER, 2, List.of("1", "2"), "заедно с прокуриста"), true))
                .startsWith("В Търговския регистър е вписан друг начин на представляване („заедно с прокуриста“).")
                .endsWith("Преди вписването длъжностно лице на Сметната палата ще провери дали подписите са достатъчни.");
        assertThat(SigningRequirement.hint(repr(UNKNOWN, 1, List.of("1"), null), true))
                .startsWith("От данните в Търговския регистър не може да се установи дали представляващите действат");
        assertThat(SigningRequirement.hint(SigningInfo.UNKNOWN, true))
                .startsWith("Търговският регистър не е върнал данни за начина на представляване.");
    }
}
