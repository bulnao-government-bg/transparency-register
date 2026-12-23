package bg.bulnao.trbg.m04.adapter.in.web;

import bg.bulnao.trbg.m04.domain.Attendee;
import bg.bulnao.trbg.m04.domain.DraftActReference;

import java.util.List;
import java.util.Optional;

/**
 * Общо преобразуване „REST заявка → домейн" за срещи — ползва се и от служебния
 * {@link MeetingController}, и от партньорския {@code PartnerMeetingController} (trbg-app),
 * за да не се дублира мапингът в два модула.
 */
public final class MeetingRequestMapper {

    private MeetingRequestMapper() {
    }

    public record AttendeeRequest(String fullName, String email, String legalEntityName, String registrationNumber) {
    }

    public static List<Attendee> toAttendees(List<AttendeeRequest> requests) {
        return requests == null ? List.of() : requests.stream()
                .map(r -> new Attendee(r.fullName(), r.email(),
                        Optional.ofNullable(r.legalEntityName()), Optional.ofNullable(r.registrationNumber())))
                .toList();
    }

    public static DraftActReference toDraftActReference(String nationalAssemblySignature, String pokConsultationNumber,
                                                        String actType, String actLink, String actDescription) {
        return new DraftActReference(
                nonBlank(nationalAssemblySignature),
                nonBlank(pokConsultationNumber),
                nonBlank(actType),
                nonBlank(actLink),
                nonBlank(actDescription));
    }

    private static Optional<String> nonBlank(String value) {
        return Optional.ofNullable(value).filter(v -> !v.isBlank());
    }
}
