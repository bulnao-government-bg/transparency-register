package bg.bulnao.trbg.m05.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface DraftActMeetingLinkJpaRepository extends JpaRepository<DraftActMeetingLinkEntity, DraftActMeetingLinkEntity.Id> {

    List<DraftActMeetingLinkEntity> findByIdDraftActId(UUID draftActId);

    List<DraftActMeetingLinkEntity> findByIdMeetingNumber(String meetingNumber);

    @org.springframework.data.jpa.repository.Query(
            "select distinct l.id.meetingNumber from DraftActMeetingLinkEntity l")
    List<String> findAllLinkedMeetingNumbers();

    Optional<DraftActMeetingLinkEntity> findByIdDraftActIdAndIdMeetingNumber(UUID draftActId, String meetingNumber);

    void deleteByIdDraftActIdAndIdMeetingNumber(UUID draftActId, String meetingNumber);
}
