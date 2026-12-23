package bg.bulnao.trbg.partner;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.DraftActReference;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Партньорска корекция без данни за акта не ги изтрива; подадено поле замества всичките. */
class PartnerMeetingAmendTest {

    private static final DraftActReference RECORDED =
            new DraftActReference(Optional.of("54-354-01-1"), Optional.empty());

    @Test
    void omitted_act_data_is_kept_and_sent_data_replaces_all_of_it() {
        assertThat(amended(null, null)).isEqualTo(RECORDED);
        assertThat(amended(null, "12345")).isEqualTo(new DraftActReference(Optional.empty(), Optional.of("12345")));
        assertThat(amended("", null)).isEqualTo(new DraftActReference(Optional.empty(), Optional.empty()));
    }

    @Test
    void an_omitted_previous_meeting_is_kept_and_an_empty_one_clears_it() {
        MeetingNumber recorded = MeetingNumber.format(2026, 7);
        assertThat(previous(recorded, null)).contains(recorded);
        assertThat(previous(recorded, "")).isEmpty();
        assertThat(previous(recorded, MeetingNumber.format(2026, 8).value())).contains(MeetingNumber.format(2026, 8));
    }

    private static Optional<MeetingNumber> previous(MeetingNumber recorded, String sent) {
        Meeting meeting = Meeting.restore(RegistryIdentifier.generate(), "A", MeetingNumber.format(2026, 9),
                Optional.of(recorded), LocalDate.of(2026, 8, 1), List.of(), List.of(), "Тема", RECORDED, Optional.empty());
        return PartnerMeetingController.amendedPreviousMeetingNumber(new PartnerMeetingController.PartnerMeetingRequest(
                LocalDate.of(2026, 8, 1), List.of(), List.of(), "Тема", null, null, null, null, null,
                "подкрепа", sent, null), meeting);
    }

    private static DraftActReference amended(String signature, String consultation) {
        Meeting meeting = Meeting.restore(RegistryIdentifier.generate(), "A", MeetingNumber.format(2026, 1),
                Optional.empty(), LocalDate.of(2026, 8, 1), List.of(), List.of(), "Тема", RECORDED, Optional.empty());
        return PartnerMeetingController.amendedDraftActReference(new PartnerMeetingController.PartnerMeetingRequest(
                LocalDate.of(2026, 8, 1), List.of(), List.of(), "Тема", signature, consultation, null, null, null,
                "подкрепа", null, null), meeting);
    }
}
