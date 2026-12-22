package bg.bulnao.trbg.m05.adapter.out.persistence;

import jakarta.persistence.*;

import java.util.UUID;

/**
 * Материализирано текущо състояние на проект на акт (работна проекция, НЕ
 * историята — историята е journal_entry в М12). Връзките към срещи се пазят отделно, в
 * draft_act_meeting_link (виж {@link DraftActMeetingLinkEntity}) — истинска many-to-many
 * свързваща таблица, не JSONB масив тук.
 */
@Entity
@Table(name = "draft_act")
public class DraftActEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "act_type", nullable = false, length = 32)
    private String actType;

    @Column(name = "identifier", length = 64)
    private String identifier;

    @Column(name = "title")
    private String title;

    @Column(name = "publication_url", nullable = false)
    private String publicationUrl;

    @Column(name = "registered_by_authority_body_code", length = 32)
    private String registeredByAuthorityBodyCode;

    protected DraftActEntity() {
    }

    public DraftActEntity(UUID id, String actType, String identifier, String title, String publicationUrl,
                           String registeredByAuthorityBodyCode) {
        this.id = id;
        this.actType = actType;
        this.identifier = identifier;
        this.title = title;
        this.publicationUrl = publicationUrl;
        this.registeredByAuthorityBodyCode = registeredByAuthorityBodyCode;
    }

    public UUID getId() { return id; }
    public String getActType() { return actType; }
    public String getIdentifier() { return identifier; }
    public String getTitle() { return title; }
    public String getPublicationUrl() { return publicationUrl; }
    public String getRegisteredByAuthorityBodyCode() { return registeredByAuthorityBodyCode; }
}
