package bg.bulnao.trbg.m05.adapter.out.persistence;

import jakarta.persistence.*;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Ред в свързващата таблица draft_act_meeting_link (many-to-many проект↔среща). */
@Entity
@Table(name = "draft_act_meeting_link")
public class DraftActMeetingLinkEntity {

    @EmbeddedId
    private Id id;

    @Column(name = "linked_at")
    private Instant linkedAt;

    protected DraftActMeetingLinkEntity() {
    }

    public DraftActMeetingLinkEntity(UUID draftActId, String meetingNumber, Instant linkedAt) {
        this.id = new Id(draftActId, meetingNumber);
        this.linkedAt = linkedAt;
    }

    public Id getId() { return id; }
    public Instant getLinkedAt() { return linkedAt; }

    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "draft_act_id")
        private UUID draftActId;
        @Column(name = "meeting_number")
        private String meetingNumber;

        protected Id() {
        }

        public Id(UUID draftActId, String meetingNumber) {
            this.draftActId = draftActId;
            this.meetingNumber = meetingNumber;
        }

        public UUID getDraftActId() { return draftActId; }
        public String getMeetingNumber() { return meetingNumber; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Id id)) return false;
            return Objects.equals(draftActId, id.draftActId) && Objects.equals(meetingNumber, id.meetingNumber);
        }

        @Override
        public int hashCode() {
            return Objects.hash(draftActId, meetingNumber);
        }
    }
}
