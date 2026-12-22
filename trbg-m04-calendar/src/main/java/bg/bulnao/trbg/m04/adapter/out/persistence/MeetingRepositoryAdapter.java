package bg.bulnao.trbg.m04.adapter.out.persistence;

import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.Attendee;
import bg.bulnao.trbg.m04.domain.DraftActReference;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.domain.OfficialAttendee;
import bg.bulnao.trbg.m04.port.out.MeetingRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class MeetingRepositoryAdapter implements MeetingRepository {

    private final MeetingJpaRepository jpaRepository;

    MeetingRepositoryAdapter(MeetingJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void save(Meeting meeting) {
        jpaRepository.save(new MeetingEntity(
                meeting.id().asUuid(),
                meeting.authorityBodyCode(),
                meeting.meetingNumber().value(),
                meeting.previousMeetingNumber().map(MeetingNumber::value).orElse(null),
                meeting.meetingDate(),
                PayloadJson.serialize(new OfficialAttendeeList(meeting.officialAttendees())),
                PayloadJson.serialize(new AttendeeList(meeting.attendees())),
                meeting.topic(),
                PayloadJson.serialize(meeting.draftActReference()),
                meeting.desiredImpact().orElse(null)));
    }

    @Override
    public void delete(RegistryIdentifier id) {
        jpaRepository.deleteById(id.asUuid());
    }

    @Override
    public Optional<Meeting> findById(RegistryIdentifier id) {
        return jpaRepository.findById(id.asUuid()).map(this::toDomain);
    }

    @Override
    public Optional<Meeting> findByMeetingNumber(MeetingNumber number) {
        return jpaRepository.findByMeetingNumber(number.value()).map(this::toDomain);
    }

    @Override
    public List<Meeting> findByPreviousMeetingNumber(MeetingNumber number) {
        return jpaRepository.findByPreviousMeetingNumber(number.value()).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Meeting> findByAuthorityBodyCode(String authorityBodyCode) {
        return jpaRepository.findByAuthorityBodyCode(authorityBodyCode).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Meeting> findAll() {
        return jpaRepository.findAll().stream().map(this::toDomain).toList();
    }

    private Meeting toDomain(MeetingEntity e) {
        return Meeting.restore(
                RegistryIdentifier.of(e.getId()),
                e.getAuthorityBodyCode(),
                MeetingNumber.of(e.getMeetingNumber()),
                Optional.ofNullable(e.getPreviousMeetingNumber()).map(MeetingNumber::of),
                e.getMeetingDate(),
                PayloadJson.deserialize(e.getOfficialAttendeesJson(), OfficialAttendeeList.class).items(),
                PayloadJson.deserialize(e.getAttendeesJson(), AttendeeList.class).items(),
                e.getTopic(),
                PayloadJson.deserialize(e.getDraftActReferenceJson(), DraftActReference.class),
                Optional.ofNullable(e.getDesiredImpact()));
    }

    /** Обвивка за (де)сериализация на списък — {@code PayloadJson} работи с {@code Class<T>}, не с generic колекции. */
    private record OfficialAttendeeList(List<OfficialAttendee> items) {
    }

    private record AttendeeList(List<Attendee> items) {
    }
}
