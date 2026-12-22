package bg.bulnao.trbg.m06.domain;

import java.time.Instant;
import java.util.UUID;

/** Метаданни на прикачен файл — без байтовете (за списъци). */
public record ContentPageAttachmentInfo(UUID id, String pageSlug, String fileName, String contentType,
                                         long byteSize, Instant uploadedAt, String uploadedBy) {
}
