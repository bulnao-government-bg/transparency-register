package bg.bulnao.trbg.m06.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

interface ContentPageAttachmentJpaRepository extends JpaRepository<ContentPageAttachmentEntity, UUID> {

    /** Метаданни без байтовете — не тегли BYTEA колоната за списъци. */
    @Query("""
            SELECT new bg.bulnao.trbg.m06.domain.ContentPageAttachmentInfo(
                a.id, a.pageSlug, a.fileName, a.contentType, a.byteSize, a.uploadedAt, a.uploadedBy)
            FROM ContentPageAttachmentEntity a
            WHERE a.pageSlug = :slug
            ORDER BY a.uploadedAt""")
    List<bg.bulnao.trbg.m06.domain.ContentPageAttachmentInfo> findInfosBySlug(String slug);
}
