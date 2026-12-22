package bg.bulnao.trbg.m06.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m06.domain.ContentPageAttachment;
import bg.bulnao.trbg.m06.domain.ContentPageAttachmentInfo;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Прикачени файлове към информационните страници. Качване/триене — само през
 * back-office (ADMINISTRATOR, виж SecurityConfig); сваляне — публично.
 */
public interface ManageContentPageAttachments {

    /** Метаданни на прикачените файлове за страница (без байтове). */
    List<ContentPageAttachmentInfo> list(String slug);

    /** Публично сваляне — файлът трябва да принадлежи на посочената страница. */
    Optional<ContentPageAttachment> download(String slug, UUID attachmentId);

    /** Качва нов файл. Непозната страница / недопустим формат / >15 MB се отхвърлят. */
    ContentPageAttachmentInfo add(String slug, String fileName, String contentType, byte[] data, Actor actor);

    void remove(String slug, UUID attachmentId, Actor actor);
}
