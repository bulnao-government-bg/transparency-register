package bg.bulnao.trbg.m06.adapter.in.web;

import bg.bulnao.trbg.m06.domain.ContentPage;
import bg.bulnao.trbg.m06.domain.ContentPageAttachmentInfo;
import bg.bulnao.trbg.m06.port.in.EditContentPage;
import bg.bulnao.trbg.m06.port.in.ManageContentPageAttachments;
import bg.bulnao.trbg.m06.port.in.ReadContentPage;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * Редакция на информационните страници през back-office — само системният
 * {@code ADMINISTRATOR} (под {@code /api/v1/admin/**}, виж SecurityConfig).
 * Наборът страници е фиксиран; редактира се само заглавие и съдържание.
 */
@RestController
@RequestMapping("/api/v1/admin/content-pages")
class ContentPageAdminController {

    private final ReadContentPage readContentPage;
    private final EditContentPage editContentPage;
    private final ManageContentPageAttachments attachments;

    ContentPageAdminController(ReadContentPage readContentPage, EditContentPage editContentPage,
                              ManageContentPageAttachments attachments) {
        this.readContentPage = readContentPage;
        this.editContentPage = editContentPage;
        this.attachments = attachments;
    }

    @GetMapping
    List<ContentPageAdminView> list() {
        return readContentPage.listAll().stream().map(ContentPageAdminController::toView).toList();
    }

    @GetMapping("/{slug}")
    ContentPageAdminView bySlug(@PathVariable String slug) {
        return readContentPage.bySlug(slug).map(ContentPageAdminController::toView)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Няма информационна страница: " + slug));
    }

    @PutMapping("/{slug}")
    ContentPageAdminView save(@PathVariable String slug, @RequestBody SaveRequest request) {
        ContentPage saved = editContentPage.edit(slug, request.title(), request.bodyMarkdown(), CurrentActor.require());
        return toView(saved);
    }

    // --- Прикачени файлове (линкове за сваляне) ---

    @GetMapping("/{slug}/attachments")
    List<AttachmentView> listAttachments(@PathVariable String slug) {
        return attachments.list(slug).stream().map(ContentPageAdminController::toView).toList();
    }

    @PostMapping("/{slug}/attachments")
    AttachmentView addAttachment(@PathVariable String slug, @RequestBody UploadRequest request) {
        byte[] data;
        try {
            data = Base64.getDecoder().decode(request.dataBase64() == null ? "" : request.dataBase64());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Невалидно съдържание на файла.");
        }
        return toView(attachments.add(slug, request.fileName(), request.contentType(), data, CurrentActor.require()));
    }

    @DeleteMapping("/{slug}/attachments/{attachmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeAttachment(@PathVariable String slug, @PathVariable UUID attachmentId) {
        attachments.remove(slug, attachmentId, CurrentActor.require());
    }

    private static ContentPageAdminView toView(ContentPage p) {
        return new ContentPageAdminView(p.slug(), p.title(), p.bodyMarkdown(), p.updatedAt(), p.updatedBy());
    }

    private static AttachmentView toView(ContentPageAttachmentInfo a) {
        return new AttachmentView(a.id().toString(), a.fileName(), a.contentType(), a.byteSize(), a.uploadedAt());
    }

    record SaveRequest(String title, String bodyMarkdown) {
    }

    record ContentPageAdminView(String slug, String title, String bodyMarkdown, Instant updatedAt, String updatedBy) {
    }

    record UploadRequest(String fileName, String contentType, String dataBase64) {
    }

    record AttachmentView(String id, String fileName, String contentType, long byteSize, Instant uploadedAt) {
    }
}
