package bg.bulnao.trbg.m06.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "content_page")
public class ContentPageEntity {

    @Id
    @Column(name = "slug", nullable = false, updatable = false)
    private String slug;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "body_markdown", nullable = false)
    private String bodyMarkdown;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false)
    private String updatedBy;

    protected ContentPageEntity() {
    }

    public ContentPageEntity(String slug, String title, String bodyMarkdown, Instant updatedAt, String updatedBy) {
        this.slug = slug;
        this.title = title;
        this.bodyMarkdown = bodyMarkdown;
        this.updatedAt = updatedAt;
        this.updatedBy = updatedBy;
    }

    public String getSlug() { return slug; }
    public String getTitle() { return title; }
    public String getBodyMarkdown() { return bodyMarkdown; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBy() { return updatedBy; }
}
