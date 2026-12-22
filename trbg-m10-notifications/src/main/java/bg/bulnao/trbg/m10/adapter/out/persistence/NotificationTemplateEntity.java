package bg.bulnao.trbg.m10.adapter.out.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "notification_template")
public class NotificationTemplateEntity {

    @Id
    @Column(name = "code", nullable = false, updatable = false, length = 64)
    private String code;

    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "subject_template", nullable = false)
    private String subjectTemplate;

    @Column(name = "body_template", nullable = false)
    private String bodyTemplate;

    /** Описание и позволени полета — от миграциите, не от UI (виж V49). */
    @Column(name = "description", updatable = false)
    private String description;

    @Column(name = "allowed_params", nullable = false, updatable = false)
    private String allowedParams;

    protected NotificationTemplateEntity() {
    }

    public NotificationTemplateEntity(String code, int version, String subjectTemplate, String bodyTemplate,
                                      String description, String allowedParams) {
        this.code = code;
        this.version = version;
        this.subjectTemplate = subjectTemplate;
        this.bodyTemplate = bodyTemplate;
        this.description = description;
        this.allowedParams = allowedParams;
    }

    public String getCode() { return code; }
    public int getVersion() { return version; }
    public String getSubjectTemplate() { return subjectTemplate; }
    public String getBodyTemplate() { return bodyTemplate; }
    public String getDescription() { return description; }
    public String getAllowedParams() { return allowedParams; }
}
