package bg.bulnao.trbg.m06.domain;

import bg.bulnao.trbg.kernel.DomainException;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Прикачен файл към информационна страница (линк за сваляне). Качва се от
 * администратор през back-office и се сервира публично по {@code id}.
 * Допустими са само документни формати; максимум 15 MB.
 */
public record ContentPageAttachment(UUID id, String pageSlug, String fileName, String contentType,
                                     long byteSize, byte[] data, Instant uploadedAt, String uploadedBy) {

    public static final long MAX_BYTES = 15L * 1024 * 1024;

    /** Допустими MIME типове — PDF, DOCX, XLSX, ODT, ODS. */
    public static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.oasis.opendocument.text",
            "application/vnd.oasis.opendocument.spreadsheet");

    public ContentPageAttachment {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(pageSlug, "pageSlug");
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(contentType, "contentType");
        Objects.requireNonNull(data, "data");
        Objects.requireNonNull(uploadedAt, "uploadedAt");
        Objects.requireNonNull(uploadedBy, "uploadedBy");
    }

    /** Валидира и създава нов прикачен файл. */
    public static ContentPageAttachment create(String pageSlug, String fileName, String contentType,
                                                byte[] data, String uploadedBy, Instant when) {
        if (fileName == null || fileName.isBlank()) {
            throw new DomainException("Липсва име на файла.");
        }
        if (data == null || data.length == 0) {
            throw new DomainException("Празен файл.");
        }
        if (data.length > MAX_BYTES) {
            throw new DomainException("Файлът надвишава 15 MB.");
        }
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new DomainException("Недопустим формат. Позволени са PDF, DOCX, XLSX, ODT, ODS.");
        }
        return new ContentPageAttachment(UUID.randomUUID(), pageSlug, fileName.strip(), contentType,
                data.length, data, when, uploadedBy);
    }
}
