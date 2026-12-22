package bg.bulnao.trbg.m04.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface MeetingJpaRepository extends JpaRepository<MeetingEntity, UUID> {

    Optional<MeetingEntity> findByMeetingNumber(String meetingNumber);

    List<MeetingEntity> findByPreviousMeetingNumber(String previousMeetingNumber);

    List<MeetingEntity> findByAuthorityBodyCode(String authorityBodyCode);
}
