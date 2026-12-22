package bg.bulnao.trbg.m06.adapter.out.persistence;

import bg.bulnao.trbg.m06.domain.ContentPageAttachment;
import bg.bulnao.trbg.m06.domain.ContentPageAttachmentInfo;
import bg.bulnao.trbg.m06.port.out.ContentPageAttachmentRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
class ContentPageAttachmentRepositoryAdapter implements ContentPageAttachmentRepository {

    private final ContentPageAttachmentJpaRepository jpaRepository;

    ContentPageAttachmentRepositoryAdapter(ContentPageAttachmentJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public List<ContentPageAttachmentInfo> findInfosBySlug(String slug) {
        return jpaRepository.findInfosBySlug(slug);
    }

    @Override
    public Optional<ContentPageAttachment> findById(UUID id) {
        return jpaRepository.findById(id).map(ContentPageAttachmentRepositoryAdapter::toDomain);
    }

    @Override
    public ContentPageAttachment save(ContentPageAttachment a) {
        ContentPageAttachmentEntity saved = jpaRepository.save(new ContentPageAttachmentEntity(
                a.id(), a.pageSlug(), a.fileName(), a.contentType(), a.byteSize(), a.data(),
                a.uploadedAt(), a.uploadedBy()));
        return toDomain(saved);
    }

    @Override
    public void deleteById(UUID id) {
        jpaRepository.deleteById(id);
    }

    private static ContentPageAttachment toDomain(ContentPageAttachmentEntity e) {
        return new ContentPageAttachment(e.getId(), e.getPageSlug(), e.getFileName(), e.getContentType(),
                e.getByteSize(), e.getData(), e.getUploadedAt(), e.getUploadedBy());
    }
}
