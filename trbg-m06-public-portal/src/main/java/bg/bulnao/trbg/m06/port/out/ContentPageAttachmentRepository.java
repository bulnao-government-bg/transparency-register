package bg.bulnao.trbg.m06.port.out;

import bg.bulnao.trbg.m06.domain.ContentPageAttachment;
import bg.bulnao.trbg.m06.domain.ContentPageAttachmentInfo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContentPageAttachmentRepository {

    List<ContentPageAttachmentInfo> findInfosBySlug(String slug);

    Optional<ContentPageAttachment> findById(UUID id);

    ContentPageAttachment save(ContentPageAttachment attachment);

    void deleteById(UUID id);
}
