package bg.bulnao.trbg.m04.adapter.out.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Материализирано текущо състояние на срещата (работна проекция, НЕ историята —
 * историята е journal_entry в М12). JSON колоните се сериализират през
 * {@code PayloadJson} (kernel), не ръчно.
 */
@Entity
@Table(name = "meeting")
public class MeetingEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "authority_body_code", nullable = false, length = 64)
    private String authorityBodyCode;

    @Column(name = "meeting_number", nullable = false, updatable = false, length = 32)
    private String meetingNumber;

    @Column(name = "previous_meeting_number", length = 32)
    private String previousMeetingNumber;

    @Column(name = "meeting_date", nullable = false)
    private LocalDate meetingDate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "official_attendees_json", nullable = false, columnDefinition = "jsonb")
    private String officialAttendeesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "attendees_json", nullable = false, columnDefinition = "jsonb")
    private String attendeesJson;

    @Column(name = "topic", nullable = false)
    private String topic;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "draft_act_reference_json", nullable = false, columnDefinition = "jsonb")
    private String draftActReferenceJson;

    @Column(name = "desired_impact")
    private String desiredImpact;

    protected MeetingEntity() {
    }

    public MeetingEntity(UUID id, String authorityBodyCode, String meetingNumber, String previousMeetingNumber,
                          LocalDate meetingDate, String officialAttendeesJson, String attendeesJson, String topic,
                          String draftActReferenceJson, String desiredImpact) {
        this.id = id;
        this.authorityBodyCode = authorityBodyCode;
        this.meetingNumber = meetingNumber;
        this.previousMeetingNumber = previousMeetingNumber;
        this.meetingDate = meetingDate;
        this.officialAttendeesJson = officialAttendeesJson;
        this.attendeesJson = attendeesJson;
        this.topic = topic;
        this.draftActReferenceJson = draftActReferenceJson;
        this.desiredImpact = desiredImpact;
    }

    public UUID getId() { return id; }
    public String getAuthorityBodyCode() { return authorityBodyCode; }
    public String getMeetingNumber() { return meetingNumber; }
    public String getPreviousMeetingNumber() { return previousMeetingNumber; }
    public LocalDate getMeetingDate() { return meetingDate; }
    public String getOfficialAttendeesJson() { return officialAttendeesJson; }
    public String getAttendeesJson() { return attendeesJson; }
    public String getTopic() { return topic; }
    public String getDraftActReferenceJson() { return draftActReferenceJson; }
    public String getDesiredImpact() { return desiredImpact; }
}
