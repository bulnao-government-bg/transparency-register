package bg.bulnao.trbg.m05.adapter.out.persistence;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m05.domain.DraftAct;
import bg.bulnao.trbg.m05.port.out.DraftActRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Component
class DraftActRepositoryAdapter implements DraftActRepository {

    private final DraftActJpaRepository jpaRepository;
    private final DraftActMeetingLinkJpaRepository linkRepository;

    DraftActRepositoryAdapter(DraftActJpaRepository jpaRepository, DraftActMeetingLinkJpaRepository linkRepository) {
        this.jpaRepository = jpaRepository;
        this.linkRepository = linkRepository;
    }

    @Override
    public void save(DraftAct draftAct) {
        // "" вместо null за identifier — Postgres третира два NULL като различни в
        // UNIQUE(act_type, identifier, publication_url), значи два акта без identifier и
        // еднакъв publicationUrl не биха се хванали от constraint-а (виж код ревюто от
        // 2026-09-05); празен низ прави индекса реално ефективен, огледално на
        // IdentityKey.of(...) в trbg-m01 за същата причина. toDomain() отдолу третира ""
        // обратно като Optional.empty().
        try {
            // flush веднага — иначе INSERT-ът се отлага до commit и catch-ът не го вижда
            jpaRepository.saveAndFlush(new DraftActEntity(
                    draftAct.id().asUuid(),
                    draftAct.actType(),
                    draftAct.identifier().orElse(""),
                    draftAct.title().orElse(null),
                    draftAct.publicationUrl(),
                    draftAct.registeredByAuthorityBodyCode().orElse(null)));
        } catch (DataIntegrityViolationException e) {
            if (!String.valueOf(e.getMostSpecificCause().getMessage()).contains("ux_draft_act_type_identifier_url")) {
                throw e;
            }
            throw new DomainException("Вече има регистриран проект на акт със същия идентификатор/URL.");
        }
    }

    @Override
    public Optional<DraftAct> findById(RegistryIdentifier id) {
        return jpaRepository.findById(id.asUuid()).map(this::toDomain);
    }

    @Override
    public List<DraftAct> findByLinkedMeetingNumber(MeetingNumber meetingNumber) {
        List<java.util.UUID> draftActIds = linkRepository.findByIdMeetingNumber(meetingNumber.value()).stream()
                .map(l -> l.getId().getDraftActId()).toList();
        return jpaRepository.findAllById(draftActIds).stream().map(this::toDomain).toList();
    }

    @Override
    public java.util.Set<String> linkedMeetingNumbers() {
        return java.util.Set.copyOf(linkRepository.findAllLinkedMeetingNumbers());
    }

    @Override
    public List<DraftAct> findAll() {
        return jpaRepository.findAll().stream().map(this::toDomain).toList();
    }

    @Override
    public List<DraftAct> findByAuthorityBodyCode(String authorityBodyCode) {
        return jpaRepository.findByRegisteredByAuthorityBodyCode(authorityBodyCode).stream().map(this::toDomain).toList();
    }

    @Override
    public void linkMeeting(RegistryIdentifier draftActId, MeetingNumber meetingNumber, Instant linkedAt) {
        linkRepository.save(new DraftActMeetingLinkEntity(draftActId.asUuid(), meetingNumber.value(), linkedAt));
    }

    @Override
    public void unlinkMeeting(RegistryIdentifier draftActId, MeetingNumber meetingNumber) {
        linkRepository.deleteByIdDraftActIdAndIdMeetingNumber(draftActId.asUuid(), meetingNumber.value());
    }

    @Override
    public Optional<Instant> findLinkedAt(RegistryIdentifier draftActId, MeetingNumber meetingNumber) {
        return linkRepository.findByIdDraftActIdAndIdMeetingNumber(draftActId.asUuid(), meetingNumber.value())
                .map(DraftActMeetingLinkEntity::getLinkedAt);
    }

    @Override
    public List<bg.bulnao.trbg.m05.domain.MeetingLink> findLinkedMeetings(RegistryIdentifier draftActId) {
        return linkRepository.findByIdDraftActId(draftActId.asUuid()).stream()
                .map(l -> new bg.bulnao.trbg.m05.domain.MeetingLink(
                        MeetingNumber.of(l.getId().getMeetingNumber()), l.getLinkedAt()))
                .toList();
    }

    private DraftAct toDomain(DraftActEntity e) {
        List<MeetingNumber> linkedMeetingNumbers = linkRepository.findByIdDraftActId(e.getId()).stream()
                .map(l -> MeetingNumber.of(l.getId().getMeetingNumber())).toList();
        return DraftAct.restore(
                RegistryIdentifier.of(e.getId()),
                e.getActType(),
                Optional.ofNullable(e.getIdentifier()).filter(s -> !s.isEmpty()),
                Optional.ofNullable(e.getTitle()),
                e.getPublicationUrl(),
                e.getRegisteredByAuthorityBodyCode(),
                linkedMeetingNumbers);
    }
}
