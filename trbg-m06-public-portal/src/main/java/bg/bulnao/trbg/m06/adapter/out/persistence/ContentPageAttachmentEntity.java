package bg.bulnao.trbg.m06.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "content_page_attachment")
public class ContentPageAttachmentEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "page_slug", nullable = false, updatable = false)
    private String pageSlug;

    @Column(name = "file_name", nullable = false, updatable = false)
    private String fileName;

    @Column(name = "content_type", nullable = false, updatable = false)
    private String contentType;

    @Column(name = "byte_size", nullable = false, updatable = false)
    private long byteSize;

    // Plain byte[] -> bytea (както issued_certificate.document) — без @Lob (Postgres large-object).
    @Column(name = "data", nullable = false, updatable = false)
    private byte[] data;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    @Column(name = "uploaded_by", nullable = false, updatable = false)
    private String uploadedBy;

    protected ContentPageAttachmentEntity() {
    }

    public ContentPageAttachmentEntity(UUID id, String pageSlug, String fileName, String contentType,
                                        long byteSize, byte[] data, Instant uploadedAt, String uploadedBy) {
        this.id = id;
        this.pageSlug = pageSlug;
        this.fileName = fileName;
        this.contentType = contentType;
        this.byteSize = byteSize;
        this.data = data;
        this.uploadedAt = uploadedAt;
        this.uploadedBy = uploadedBy;
    }

    public UUID getId() { return id; }
    public String getPageSlug() { return pageSlug; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public long getByteSize() { return byteSize; }
    public byte[] getData() { return data; }
    public Instant getUploadedAt() { return uploadedAt; }
    public String getUploadedBy() { return uploadedBy; }
}
