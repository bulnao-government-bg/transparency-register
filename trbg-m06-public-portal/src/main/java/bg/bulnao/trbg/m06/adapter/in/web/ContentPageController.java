package bg.bulnao.trbg.m06.adapter.in.web;

import bg.bulnao.trbg.m06.domain.ContentPage;
import bg.bulnao.trbg.m06.domain.ContentPageAttachment;
import bg.bulnao.trbg.m06.port.in.ManageContentPageAttachments;
import bg.bulnao.trbg.m06.port.in.ReadContentPage;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Публично четене на информационните страници (Политика за достъпност, Нормативна
 * уредба, ЧЗВ и т.н.) — без автентикация (под {@code /api/v1/public/**}, виж
 * SecurityConfig). Редакцията е в {@code ContentPageAdminController}.
 */
@RestController
@RequestMapping("/api/v1/public/content-pages")
class ContentPageController {

    private final ReadContentPage readContentPage;
    private final ManageContentPageAttachments attachments;

    ContentPageController(ReadContentPage readContentPage, ManageContentPageAttachments attachments) {
        this.readContentPage = readContentPage;
        this.attachments = attachments;
    }

    /** Списък за навигацията на публичния фронтенд (само slug + заглавие). */
    @GetMapping
    List<ContentPageSummary> list() {
        return readContentPage.listAll().stream()
                .map(p -> new ContentPageSummary(p.slug(), p.title())).toList();
    }

    @GetMapping("/{slug}")
    ContentPageView bySlug(@PathVariable String slug) {
        return readContentPage.bySlug(slug).map(ContentPageController::toView)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Няма информационна страница: " + slug));
    }

    /** Публично сваляне на прикачен файл (линкът се вмъква в Markdown тялото на страницата). */
    @GetMapping("/{slug}/attachments/{attachmentId}")
    ResponseEntity<byte[]> downloadAttachment(@PathVariable String slug, @PathVariable UUID attachmentId) {
        ContentPageAttachment a = attachments.download(slug, attachmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Файлът не е намерен."));
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(a.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(a.contentType()))
                .body(a.data());
    }

    private static ContentPageView toView(ContentPage p) {
        return new ContentPageView(p.slug(), p.title(), p.bodyMarkdown(), p.updatedAt());
    }

    record ContentPageSummary(String slug, String title) {
    }

    record ContentPageView(String slug, String title, String bodyMarkdown, Instant updatedAt) {
    }
}
